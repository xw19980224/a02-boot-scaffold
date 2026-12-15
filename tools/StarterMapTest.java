import java.nio.file.Files;
import java.nio.file.Path;

/** 不下载依赖，通过小型多模块 POM 验证生成逻辑。 */
public final class StarterMapTest {
    private static String dep(String id, String options) {
        return "<dependency><groupId>com.a02.boot</groupId><artifactId>a02-spring-boot-starter-"
                + id + "</artifactId>" + options + "</dependency>";
    }

    private static void pom(Path root, String dir, String id, String body) throws Exception {
        Path module = Files.createDirectories(root.resolve(dir));
        Files.writeString(module.resolve("pom.xml"),
                "<project xmlns=\"http://maven.apache.org/POM/4.0.0\"><artifactId>"
                        + id + "</artifactId>" + body + "</project>");
    }

    public static void main(String[] args) throws Exception {
        Path root = Files.createTempDirectory(Files.createDirectories(Path.of("target")), "starter map ");
        try {
            pom(root, "", "root", "<modules><module>a02-app</module><module>web</module>"
                    + "<module>core</module><module>extra</module><module>shared</module></modules>");
            pom(root, "a02-app", "a02-app", "<modules><module>demo</module></modules>");
            pom(root, "a02-app/demo", "demo", "<dependencyManagement><dependencies>" + dep("extra", "")
                    + "</dependencies></dependencyManagement><dependencies>"
                    + dep("web", "<scope>runtime</scope>") + dep("shared", "")
                    + dep("extra", "<scope>test</scope>") + "</dependencies>");
            pom(root, "web", "a02-spring-boot-starter-web", "<dependencies>" + dep("core", "")
                    + dep("shared", "") + dep("extra", "<optional>true</optional>") + "</dependencies>");
            pom(root, "core", "a02-spring-boot-starter-core", "<dependencies>" + dep("web", "") + "</dependencies>");
            pom(root, "shared", "a02-spring-boot-starter-shared", "");
            pom(root, "extra", "a02-spring-boot-starter-extra", "");

            String table = new StarterMap().generate(root);
            if (!table.contains("| `demo` | `shared`、`web` | `core` |")
                    || !table.contains("\n\n`extra`\n")) {
                throw new AssertionError(table);
            }
        } finally {
            try (var files = Files.walk(root)) {
                for (Path path : files.sorted(java.util.Comparator.reverseOrder()).toList()) {
                    Files.delete(path);
                }
            }
        }
    }
}
