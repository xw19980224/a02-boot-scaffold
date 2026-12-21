package com.a02.boot.framework.common.utils;

import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * 树结构工具类。
 */
public final class TreeUtils {

    private TreeUtils() {
    }

    /**
     * 将平铺数据映射为另一种节点（如 record），不向输入对象回写子节点。
     * 父 ID 为空、缺失或指向自身时作为根。根和同级节点保持输入顺序。
     * mapper 在子节点全部就绪后调用，应返回非空结果且不修改输入。
     * 根列表和传给 mapper 的子列表只读，节点内其他字段由 mapper 负责复制。
     *
     * @throws IllegalArgumentException 节点 ID 为空、重复或存在多节点环
     */
    public static <T, K, R> List<R> mapTree(
            Collection<T> rows, Function<T, K> idGetter, Function<T, K> parentIdGetter,
            BiFunction<T, List<R>, R> mapper
    ) {
        Objects.requireNonNull(idGetter, "idGetter");
        Objects.requireNonNull(parentIdGetter, "parentIdGetter");
        Objects.requireNonNull(mapper, "mapper");
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }

        // 仅在临时节点上挂接，避免多次构树共享可变的 children。
        class Branch {
            final T row;
            final K id;
            final K parent;
            List<Branch> children;
            R result;

            Branch(T row) {
                this.row = row;
                this.id = idGetter.apply(row);
                K parentId = parentIdGetter.apply(row);
                this.parent = Objects.equals(id, parentId) ? null : parentId;
            }
        }

        List<Branch> branches = rows.stream().map(Branch::new).toList();
        List<Branch> roots = buildTree(branches, b -> b.id, b -> b.parent, (b, c) -> b.children = c);

        // 按层收集后逆序生成，深树不占用递归调用栈。
        List<Branch> order = new ArrayList<>(roots);
        for (int i = 0; i < order.size(); i++) {
            order.addAll(order.get(i).children);
        }
        if (order.size() != branches.size()) {
            throw new IllegalArgumentException("cycle in parent IDs");
        }
        for (int i = order.size() - 1; i >= 0; i--) {
            Branch b = order.get(i);
            List<R> children = b.children.isEmpty() ? List.of()
                    : b.children.stream().map(c -> c.result).toList();
            b.result = Objects.requireNonNull(mapper.apply(b.row, children), "mapper result");
        }
        return roots.stream().map(b -> b.result).toList();
    }

    /**
     * 将平铺列表构建为树结构。
     * <p>
     * 根节点判定规则：
     * <br>1. parentId 为 null；
     * <br>2. parentId 未找到对应父节点；
     * <br>3. parentId 与当前节点 id 相同（自引用）。
     * </p>
     *
     * @param nodes          平铺节点列表
     * @param idGetter       节点 id 获取函数
     * @param parentIdGetter 节点 parentId 获取函数
     * @param childrenSetter 节点 children 赋值函数
     * @return 树结构根节点列表
     */
    public static <T, K> List<T> buildTree(
            Collection<T> nodes,
            Function<T, K> idGetter,
            Function<T, K> parentIdGetter,
            BiConsumer<T, List<T>> childrenSetter
    ) {
        return buildTree(nodes, idGetter, parentIdGetter, childrenSetter, null);
    }

    /**
     * 将平铺列表构建为树结构，并指定根节点 parentId。
     *
     * @param nodes          平铺节点列表
     * @param idGetter       节点 id 获取函数
     * @param parentIdGetter 节点 parentId 获取函数
     * @param childrenSetter 节点 children 赋值函数
     * @param rootParentId   根节点 parentId 标识（例如 0L）；传 null 表示不指定
     * @return 树结构根节点列表
     */
    public static <T, K> List<T> buildTree(
            Collection<T> nodes,
            Function<T, K> idGetter,
            Function<T, K> parentIdGetter,
            BiConsumer<T, List<T>> childrenSetter,
            K rootParentId
    ) {
        Objects.requireNonNull(idGetter, "idGetter");
        Objects.requireNonNull(parentIdGetter, "parentIdGetter");
        Objects.requireNonNull(childrenSetter, "childrenSetter");

        if (nodes == null || nodes.isEmpty()) {
            return Collections.emptyList();
        }

        List<T> nodeList = new ArrayList<>(nodes);
        Map<K, T> idToNodeMap = new LinkedHashMap<>(nodeList.size() * 2);
        Map<T, List<T>> childrenMap = new IdentityHashMap<>(nodeList.size());

        // 将列表转为Map，key为ID，值为对象。并且初始化对象的子节点
        for (T node : nodeList) {
            K id = idGetter.apply(node);
            if (id == null) {
                throw new IllegalArgumentException("node id can not be null: " + node);
            }
            if (idToNodeMap.containsKey(id)) {
                throw new IllegalArgumentException("duplicate node id: " + id);
            }
            idToNodeMap.put(id, node);

            List<T> children = new ArrayList<>();
            childrenMap.put(node, children);
            childrenSetter.accept(node, children);
        }

        List<T> roots = new ArrayList<>();
        for (T node : nodeList) {
            // 获取节点ID
            K id = idGetter.apply(node);
            // 获取parent ID
            K parentId = parentIdGetter.apply(node);

            if (Objects.equals(parentId, rootParentId)) {
                roots.add(node);
            } else if (rootParentId == null && !idToNodeMap.containsKey(parentId)) {
                roots.add(node);
            } else {
                T parent = idToNodeMap.get(parentId);
                if (parent != null) {
                    childrenMap.get(parent).add(node);
                }
            }
        }

        return roots;
    }
}
