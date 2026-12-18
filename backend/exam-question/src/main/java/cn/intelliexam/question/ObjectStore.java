package cn.intelliexam.question;

import cn.intelliexam.common.*;
import cn.intelliexam.security.Actor;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.auth.credentials.*;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

import java.net.URI;
import java.time.Duration;
import java.util.UUID;

/** 客户端永远不直接持有对象库凭据，数据库只保存随机对象键。 */
@Service
public class ObjectStore {
    private final Db db;
    private final S3Client s3;
    private final String bucket;
    public ObjectStore(Db db,@Value("${S3_ENDPOINT:}") String endpoint,@Value("${S3_BUCKET:intelliexam}") String bucket,
        @Value("${S3_ACCESS_KEY:}") String key,@Value("${S3_SECRET_KEY:}") String secret){
        this.db=db;this.bucket=bucket;
        s3=endpoint.isBlank()||key.isBlank()||secret.isBlank()?null:S3Client.builder()
            .endpointOverride(URI.create(endpoint)).region(Region.US_EAST_1).forcePathStyle(true)
            .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(key,secret)))
            .overrideConfiguration(c->c.apiCallAttemptTimeout(Duration.ofSeconds(8)).apiCallTimeout(Duration.ofSeconds(20)))
            .build();
    }
    @PreDestroy
    void close(){if(s3!=null)s3.close();}

    public long save(long course,String purpose,String name,String mime,byte[] bytes){
        if(s3==null) throw Problem.unavailable("私有存储未配置");
        String object=course+"/"+UUID.randomUUID();
        try{
            s3.putObject(r->r.bucket(bucket).key(object).contentType(mime),RequestBody.fromBytes(bytes));
        }catch(RuntimeException e){throw Problem.unavailable("附件存储失败，请检查私有桶和服务状态");}
        try{
            return db.insert("""
                insert into file_resource(course_id,object_key,original_name,mime_type,bytes_size,sha256,purpose,created_by)
                values(?,?,?,?,?,?,?,?)
                """,course,object,QuestionRules.text(name,200),mime,bytes.length,Crypto.digest(bytes),purpose,Actor.userId());
        }catch(RuntimeException ex){
            s3.deleteObject(r->r.bucket(bucket).key(object));throw ex;
        }
    }

    public byte[] read(Row file){
        if(s3==null)throw Problem.unavailable("私有存储未配置");
        byte[] data;
        try{
            data=s3.getObjectAsBytes(r->r.bucket(bucket).key(file.str("objectKey"))).asByteArray();
        }catch(RuntimeException e){throw Problem.unavailable("无法读取附件，请稍后再试");}
        if(!Crypto.same(Crypto.digest(data),file.str("sha256")))throw Problem.unavailable("附件完整性检查失败");
        return data;
    }
}
