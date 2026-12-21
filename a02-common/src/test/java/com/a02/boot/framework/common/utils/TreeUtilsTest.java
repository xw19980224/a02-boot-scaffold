package com.a02.boot.framework.common.utils;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TreeUtilsTest {

    @Test
    void selfParentIsARootAndKeepsItsRealChildren() {
        Node root = new Node(1, 1);
        Node child = new Node(2, 1);

        List<Node> roots = TreeUtils.buildTree(
                List.of(child, root), node -> node.id, node -> node.parentId, Node::setChildren);

        assertEquals(List.of(root), roots);
        assertEquals(List.of(child), root.children);
        assertEquals(List.of(), child.children);
    }

    @Test
    void explicitRootMarkerExcludesSelfParentWithoutCreatingACycle() {
        Node root = new Node(1, 0);
        Node other = new Node(2, 2);

        List<Node> roots = TreeUtils.buildTree(
                List.of(root, other), node -> node.id, node -> node.parentId, Node::setChildren, 0);

        assertEquals(List.of(root), roots);
        assertEquals(List.of(), other.children);
    }

    @Test
    void defaultRootsKeepInputOrder() {
        Node orphan = new Node(1, 99);
        Node self = new Node(2, 2);
        Node top = new Node(3, null);
        List<Node> nodes = List.of(orphan, self, top);

        assertEquals(nodes, TreeUtils.buildTree(
                nodes, node -> node.id, node -> node.parentId, Node::setChildren));
    }

    private static final class Node {
        final int id;
        final Integer parentId;
        List<Node> children;

        Node(int id, Integer parentId) {
            this.id = id;
            this.parentId = parentId;
        }

        void setChildren(List<Node> children) {
            this.children = children;
        }
    }
}
