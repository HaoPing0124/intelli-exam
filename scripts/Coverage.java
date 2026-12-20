import java.io.File;
import java.nio.file.*;
import java.util.*;
import org.jacoco.core.analysis.*;
import org.jacoco.core.tools.ExecFileLoader;

/** 逐模块读取编译产物，未生成 exec 的模块也计入总分母，避免只统计有测试的类。 */
class Coverage {
    public static void main(String[] args) throws Exception {
        var loader = new ExecFileLoader();
        List<Path> modules;
        try (var list = Files.list(Path.of("backend"))) {
            modules = list.filter(p -> Files.isDirectory(p.resolve("src/main/java")))
                .sorted().toList();
        }
        for (var m : modules) {
            var exec = m.resolve("target/jacoco.exec");
            if (Files.exists(exec)) loader.load(exec.toFile());
        }
        for (var path : args) loader.load(new File(path));
        var counter = new CoverageBuilder();
        var analyzer = new Analyzer(loader.getExecutionDataStore(), counter);
        for (var m : modules) {
            var classes = m.resolve("target/classes");
            if (!Files.isDirectory(classes)) throw new IllegalStateException("缺少构建产物 " + m);
            analyzer.analyzeAll(classes.toFile());
        }
        if (!counter.getNoMatchClasses().isEmpty()) throw new IllegalStateException("覆盖数据与字节码不匹配，请清理旧的测试产物后重测");
        var bundle = counter.getBundle("IntelliExam");
        var line = bundle.getLineCounter();
        System.out.printf(Locale.ROOT, "全后端行覆盖 %d/%d (%.2f%%)%n", line.getCoveredCount(),line.getTotalCount(),100*line.getCoveredRatio());
        for (var name : List.of("assistant", "rubric", "gateway")) {
            var pkg = bundle.getPackages().stream().filter(p -> p.getName().equals("cn/intelliexam/ai/" + name))
                    .findFirst().orElseThrow();
            var lines = pkg.getLineCounter();
            System.out.printf(Locale.ROOT, "ai/%s 行覆盖 %d/%d (%.2f%%)%n", name,
                    lines.getCoveredCount(), lines.getTotalCount(), 100 * lines.getCoveredRatio());
        }
        for (var group : List.of(Set.of("Blueprint","Assembly","Examiner","Optimizer","Quality"),Set.of("ExamClock"),Set.of("Marking"))) {
            int hit=0, all=0;
            var found = new TreeSet<String>();
            for(var c:counter.getClasses()){
                var name = c.getName().substring(c.getName().lastIndexOf('/')+1).split("\\$")[0];
                if(!group.contains(name))continue;
                found.add(name);
                hit+=c.getBranchCounter().getCoveredCount();
                all+=c.getBranchCounter().getTotalCount();
            }
            if(!found.equals(group)||all==0)throw new IllegalStateException("缺失统计对象 "+group);
            System.out.printf(Locale.ROOT,"%s 分支 %d/%d (%.2f%%)%n",found,hit,all,100.0*hit/all);
        }
    }
}
