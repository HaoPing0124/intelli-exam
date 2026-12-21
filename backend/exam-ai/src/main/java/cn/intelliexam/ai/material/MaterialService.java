package cn.intelliexam.ai.material;

import cn.intelliexam.ai.gateway.ModelGateway;
import cn.intelliexam.common.*;
import cn.intelliexam.course.CourseAccess;
import cn.intelliexam.question.DocumentReader;
import cn.intelliexam.question.ObjectStore;
import cn.intelliexam.security.Actor;
import cn.intelliexam.security.Audit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.util.*;

/**
 * R18 课件版本、分块、向量索引与权限预过滤检索服务。
 * 网络调用（向量化）严格在数据库事务外执行；新版本索引完成后原子切换 active_version_id；
 * 撤权或删除立即阻断读取，且迟到索引任务核对版本和撤权状态、禁止复活已删课件。
 */
@Service
public class MaterialService {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private final Db db;
    private final CourseAccess access;
    private final ObjectStore store;
    private final ModelGateway gateway;
    private final Audit audit;
    private final TransactionTemplate tx;
    private final VectorIndex vectorIndex = new VectorIndex.ExactCosine();

    public MaterialService(Db db, CourseAccess access, ObjectStore store, ModelGateway gateway,
                           Audit audit, TransactionTemplate tx) {
        this.db = db;
        this.access = access;
        this.store = store;
        this.gateway = gateway;
        this.audit = audit;
        this.tx = tx;
    }

    public record SearchRequest(long courseId, String query, Long pointId, Integer topK) {}
    public record SearchResult(String mode, String embeddingModel, List<VectorIndex.ScoredChunk> chunks) {}

    public List<Row> list(long courseId) {
        Actor.require("ai.teach");
        access.teacher(courseId);
        return db.list("""
                select m.id, m.course_id, m.title, m.active_version_id, m.created_at, m.updated_at,
                       v.version_no, v.file_name, v.file_ext, v.status, v.embedding_model, v.vector_dim,
                       v.chunk_count, v.indexed_at
                from material m
                left join material_version v on v.id = m.active_version_id
                where m.course_id = ? and m.revoked_at is null
                order by m.updated_at desc, m.id desc
                """, courseId);
    }

    /** 上传课件并构建版本索引。如传入 materialId 则在其下追加新版本并原子切换。 */
    public Row upload(long courseId, Long materialId, Long pointId, String title,
                      String filename, String mimeType, byte[] bytes) {
        Actor.require("ai.teach");
        access.teacher(courseId);
        if (pointId != null) access.assertPoint(courseId, pointId);

        // 1. 严格格式校验与结构化提取（扫描件无文本直接拒绝）
        String ext = DocumentReader.format(filename, bytes);
        List<DocumentReader.Part> parts = DocumentReader.extract(filename, bytes);
        List<Chunker.Chunk> chunks = Chunker.split(parts);
        Problem.require(!chunks.isEmpty(), "课件未提取到可分块文本");

        // 2. 存入私有对象存储（事务外，失败不留脏记录）
        long fileId = store.save(courseId, "MATERIAL", filename,
                mimeType == null || mimeType.isBlank() ? "application/octet-stream" : mimeType, bytes);
        String sha256 = Crypto.digest(bytes);
        String rawTitle = (title == null || title.isBlank() ? filename : title).trim();
        final String cleanTitle = rawTitle.length() > 200 ? rawTitle.substring(0, 200) : rawTitle;

        // 3. 短事务创建 material / material_version / index_job
        long actorId = Actor.userId();
        record Created(long matId, long verId, long jobId, int versionNo) {}
        Created created = tx.execute(status -> {
            long mId;
            int nextVer;
            if (materialId == null) {
                mId = db.insert("insert into material(course_id,title,created_by) values(?,?,?)",
                        courseId, cleanTitle, actorId);
                nextVer = 1;
            } else {
                var existing = db.one("select id, course_id, revoked_at from material where id=? for update", materialId);
                if (existing.id("courseId") != courseId || existing.get("revokedAt") != null) {
                    throw Problem.missing();
                }
                mId = materialId;
                nextVer = db.one("select coalesce(max(version_no),0) m from material_version where material_id=?", mId)
                        .num("m") + 1;
            }
            long vId = db.insert("""
                    insert into material_version(material_id,course_id,version_no,file_id,file_name,file_ext,sha256,status,created_by)
                    values(?,?,?,?,?,?,?,'INDEXING',?)
                    """, mId, courseId, nextVer, fileId, filename.length() > 200 ? filename.substring(0, 200) : filename,
                    ext, sha256, actorId);
            long jId = db.insert("""
                    insert into index_job(material_id,version_id,course_id,status,attempts)
                    values(?,?,?,'RUNNING',1)
                    """, mId, vId, courseId);
            return new Created(mId, vId, jId, nextVer);
        });
        if (created == null) throw Problem.unavailable("课件版本创建失败");

        // 4. 事务外执行向量化（若向量模型可用）
        boolean embedEnabled = gateway.embedRoute(ModelGateway.Data.MATERIAL).available();
        List<double[]> vectors = new ArrayList<>(chunks.size());
        String embedModel = null;
        Integer vectorDim = null;
        try {
            if (embedEnabled) {
                for (var ch : chunks) {
                    var vec = gateway.embed(new ModelGateway.Request(
                            actorId, courseId, ModelGateway.Data.MATERIAL,
                            "material.embed", "v1", null, ch.content()));
                    if (embedModel == null) {
                        embedModel = vec.model();
                        vectorDim = vec.values().length;
                    } else if (!embedModel.equals(vec.model()) || vectorDim != vec.values().length) {
                        throw new ModelGateway.Unavailable("AI_VECTOR_SPACE_MISMATCH");
                    }
                    vectors.add(vec.values());
                }
            }
        } catch (RuntimeException ex) {
            tx.executeWithoutResult(s -> {
                String msg = ex.getMessage() == null ? "向量化失败" : ex.getMessage();
                if (msg.length() > 280) msg = msg.substring(0, 280);
                db.update("update material_version set status='FAILED', error_message=? where id=?", msg, created.verId());
                db.update("update index_job set status='FAILED', error_message=?, finished_at=utc_timestamp(3) where id=?",
                        msg, created.jobId());
            });
            throw ex;
        }

        // 5. 短事务写入分块并原子切换 active_version_id（核对未撤权，禁止迟到任务复活）
        final String finalEmbedModel = embedModel;
        final Integer finalVectorDim = vectorDim;
        Boolean switched = tx.execute(status -> {
            var mat = db.one("select id, revoked_at from material where id=? for update", created.matId());
            if (mat.get("revokedAt") != null) {
                db.update("update material_version set status='REVOKED' where id=?", created.verId());
                db.update("update index_job set status='STALE', error_message='课件已撤权，跳过切换', finished_at=utc_timestamp(3) where id=?",
                        created.jobId());
                return false;
            }
            for (int i = 0; i < chunks.size(); i++) {
                var ch = chunks.get(i);
                String vecJson = vectors.isEmpty() ? null : JSON.writeValueAsString(vectors.get(i));
                db.insert("""
                        insert into material_chunk(material_id,version_id,course_id,point_id,seq_no,location,
                          char_offset,char_length,content,content_hash,embedding_json,embedding_model,vector_dim)
                        values(?,?,?,?,?,?,?,?,?,?,?,?,?)
                        """, created.matId(), created.verId(), courseId, pointId, ch.seqNo(), ch.location(),
                        ch.charOffset(), ch.charLength(), ch.content(), ch.contentHash(),
                        vecJson, finalEmbedModel, finalVectorDim);
            }
            db.update("""
                    update material_version set status='READY', embedding_model=?, vector_dim=?,
                      chunk_count=?, indexed_at=utc_timestamp(3) where id=?
                    """, finalEmbedModel, finalVectorDim, chunks.size(), created.verId());
            db.update("update material set active_version_id=? where id=?", created.verId(), created.matId());
            db.update("update index_job set status='SUCCEEDED', finished_at=utc_timestamp(3) where id=?", created.jobId());
            audit.record("MATERIAL_UPLOAD", String.valueOf(created.matId()),
                    "version=" + created.versionNo() + ",chunks=" + chunks.size());
            return true;
        });

        if (!Boolean.TRUE.equals(switched)) {
            throw Problem.conflict("课件在索引期间已被撤权或删除");
        }
        return new Row()
                .with("materialId", String.valueOf(created.matId()))
                .with("versionId", String.valueOf(created.verId()))
                .with("versionNo", created.versionNo())
                .with("chunkCount", chunks.size())
                .with("embeddingModel", embedModel)
                .with("vectorDim", vectorDim);
    }

    /** 权限预过滤检索：仅返回当前课程、未撤权、当前生效版本的 Top-K 片段。 */
    public SearchResult search(SearchRequest req) {
        Actor.require("ai.teach");
        Problem.require(req != null && req.courseId() > 0, "请先选择课程");
        Problem.require(req.query() != null && !req.query().isBlank() && req.query().length() <= 1000,
                "检索内容长度须在 1 到 1000 字之间");
        access.teacher(req.courseId());
        if (req.pointId() != null) access.assertPoint(req.courseId(), req.pointId());
        int topK = req.topK() == null ? 5 : Math.max(1, Math.min(req.topK(), 15));

        var sql = new StringBuilder("""
                select c.id, c.material_id, c.version_id, c.location, c.content, c.embedding_json, c.embedding_model
                from material_chunk c
                join material m on m.id = c.material_id and m.active_version_id = c.version_id
                where c.course_id = ? and m.course_id = ? and m.revoked_at is null and c.deleted_at is null
                """);
        List<Object> args = new ArrayList<>();
        args.add(req.courseId());
        args.add(req.courseId());
        if (req.pointId() != null) {
            sql.append(" and c.point_id = ?");
            args.add(req.pointId());
        }
        sql.append(" order by c.id desc limit 1000");

        var rows = db.list(sql.toString(), args.toArray());
        if (rows.isEmpty()) return new SearchResult("EMPTY", "", List.of());

        List<VectorIndex.IndexedChunk> candidates = new ArrayList<>(rows.size());
        for (var r : rows) {
            double[] vec = null;
            String vj = r.str("embeddingJson");
            if (vj != null && !vj.isBlank()) {
                try {
                    vec = JSON.readValue(vj, double[].class);
                } catch (RuntimeException ignored) {}
            }
            candidates.add(new VectorIndex.IndexedChunk(
                    r.id(), r.id("materialId"), r.id("versionId"),
                    r.str("location"), r.str("content"), r.str("embeddingModel"), vec));
        }

        var embedRoute = gateway.embedRoute(ModelGateway.Data.MATERIAL);
        if (embedRoute.available()) {
            var qVec = gateway.embed(new ModelGateway.Request(
                    Actor.userId(), req.courseId(), ModelGateway.Data.MATERIAL,
                    "material.query_embed", "v1", null, req.query().trim()));
            var hits = vectorIndex.search(qVec.values(), qVec.model(), candidates, topK);
            if (!hits.isEmpty()) {
                return new SearchResult("VECTOR_COSINE", qVec.model(), hits);
            }
        }
        return new SearchResult("LEXICAL_FALLBACK", "", VectorIndex.lexicalFallback(req.query(), candidates, topK));
    }

    /** 撤权/删除课件：立即阻断读取与检索，标记分块删除，不破坏已发布试卷的历史快照引用。 */
    public void revoke(long materialId) {
        Actor.require("ai.teach");
        tx.executeWithoutResult(status -> {
            var m = db.one("select id, course_id, revoked_at from material where id=? for update", materialId);
            access.teacher(m.id("courseId"));
            if (m.get("revokedAt") != null) return;
            db.update("update material set revoked_at=utc_timestamp(3), active_version_id=null where id=?", materialId);
            db.update("update material_version set status='REVOKED' where material_id=?", materialId);
            db.update("update material_chunk set deleted_at=utc_timestamp(3) where material_id=? and deleted_at is null",
                    materialId);
            audit.record("MATERIAL_REVOKE", String.valueOf(materialId), "immediate read block");
        });
    }

    /** 展示引文时再次鉴权并核验撤权状态。 */
    public Row readChunk(long chunkId) {
        Actor.require("ai.teach");
        var list = db.list("""
                select c.id, c.material_id, c.version_id, c.course_id, c.location, c.char_offset, c.content,
                       c.deleted_at, m.title, m.revoked_at
                from material_chunk c
                join material m on m.id = c.material_id
                where c.id = ?
                """, chunkId);
        if (list.isEmpty()) throw Problem.missing();
        var row = list.getFirst();
        access.teacher(row.id("courseId"));
        if (row.get("revokedAt") != null || row.get("deletedAt") != null) {
            return new Row()
                    .with("chunkId", String.valueOf(chunkId))
                    .with("accessible", false)
                    .with("reason", "原课件已撤权或删除，出处原文不可访问");
        }
        return new Row()
                .with("chunkId", String.valueOf(chunkId))
                .with("materialId", String.valueOf(row.id("materialId")))
                .with("versionId", String.valueOf(row.id("versionId")))
                .with("title", row.str("title"))
                .with("location", row.str("location"))
                .with("charOffset", row.num("charOffset"))
                .with("content", row.str("content"))
                .with("accessible", true);
    }
}
