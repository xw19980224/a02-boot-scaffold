import org.w3c.dom.Node;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.xpath.XPathFactory;
import javax.xml.xpath.XPathNodes;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** 从仓库的显式 POM 声明生成导航表。只用 JDK 17，离线运行。 */
public final class StarterMap {
    private static final String PREFIX = "a02-spring-boot-starter-";
    private record Dependency(String id, boolean optional) {}

    private final Map<String, List<Dependency>> graph = new TreeMap<>();
    private final Set<String> apps = new TreeSet<>();
    private final Set<Path> visited = new HashSet<>();

    public static void main(String[] args) throws Exception {
        if (args.length > 1 || (args.length == 1 && !args[0].equals("--check"))) {
            throw new IllegalArgumentException("java tools/StarterMap.java [--check]");
        }
        String table = new StarterMap().generate(Path.of("."));
        Path file = Path.of("docs/starter-map.md");
        if (args.length == 0) {
            Files.createDirectories(file.getParent());
            Files.writeString(file, table);
        } else if (!Files.isRegularFile(file) || !Files.readString(file).replace("\r\n", "\n").equals(table)) {
            throw new IllegalStateException("请运行 java tools/StarterMap.java 更新 " + file);
        }
    }

    private void load(Path root, Path dir) throws Exception {
        if (!dir.startsWith(root) || !visited.add(dir)) {
            throw new IllegalArgumentException("模块目录越界或重复 " + dir);
        }
        var factory = DocumentBuilderFactory.newDefaultInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        var pom = factory.newDocumentBuilder().parse(dir.resolve("pom.xml").toFile());
        var xpath = XPathFactory.newDefaultInstance().newXPath();
        String id = xpath.evaluate("/project/artifactId", pom).strip();
        List<Dependency> deps = new ArrayList<>();
        if (id.isBlank() || graph.putIfAbsent(id, deps) != null) {
            throw new IllegalArgumentException("模块名为空或重复 " + dir);
        }
        if (root.resolve("a02-app").equals(dir.getParent())
                && !"pom".equals(xpath.evaluate("/project/packaging", pom).strip())) {
            apps.add(id);
        }
        for (Node dep : xpath.evaluateExpression("/project/dependencies/dependency", pom, XPathNodes.class)) {
            String group = xpath.evaluate("groupId", dep).strip();
            String scope = xpath.evaluate("scope", dep).strip();
            if (!group.equals("com.a02.boot") || !Set.of("", "compile", "runtime").contains(scope)) {
                continue;
            }
            deps.add(new Dependency(xpath.evaluate("artifactId", dep).strip(),
                    Boolean.parseBoolean(xpath.evaluate("optional", dep).strip())));
        }
        for (Node module : xpath.evaluateExpression("/project/modules/module", pom, XPathNodes.class)) {
            load(root, dir.resolve(module.getTextContent().strip()).toRealPath());
        }
    }

    private SortedSet<String> reachable(String start) {
        var seen = new TreeSet<String>();
        var queue = new ArrayDeque<String>();
        queue.add(start);
        while (!queue.isEmpty()) {
            String id = queue.remove();
            for (var edge : graph.getOrDefault(id, List.of())) {
                if (edge.optional() && !id.equals(start)) continue;
                if (graph.containsKey(edge.id()) && seen.add(edge.id())) queue.add(edge.id());
            }
        }
        seen.remove(start);
        return seen;
    }

    private String starters(Collection<String> ids) {
        var names = ids.stream().distinct().filter(id -> id.startsWith(PREFIX))
                .map(id -> "`" + id.substring(PREFIX.length()) + "`").sorted().toList();
        return names.isEmpty() ? "—" : String.join("、", names);
    }

    String generate(Path root) throws Exception {
        root = root.toRealPath();
        load(root, root);
        if (apps.isEmpty()) throw new IllegalStateException("a02-app 下没有应用模块");
        var text = new StringBuilder("""
                # 应用与 starter 依赖表

                由 `java tools/StarterMap.java` 生成。表中省略 `a02-spring-boot-starter-` 前缀。

                | 应用 | 直接声明 | 仅间接引入 |
                | --- | --- | --- |
                """);
        var unused = new TreeSet<>(graph.keySet());
        for (String app : apps) {
            var direct = graph.get(app).stream().map(Dependency::id).filter(graph::containsKey).toList();
            var indirect = reachable(app);
            unused.removeAll(indirect);
            indirect.removeAll(direct);
            text.append("| `").append(app).append("` | ").append(starters(direct))
                    .append(" | ").append(starters(indirect)).append(" |\n");
        }
        return text.append("\n当前各应用均未引入的 starter\n\n").append(starters(unused)).append("\n")
                .append("\n[统计范围及复核方法](../README.md#starter-map)\n").toString();
    }
}
