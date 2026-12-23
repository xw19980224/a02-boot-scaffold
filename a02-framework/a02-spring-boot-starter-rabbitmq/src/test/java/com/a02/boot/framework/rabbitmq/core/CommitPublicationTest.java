package com.a02.boot.framework.rabbitmq.core;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CommitPublicationTest {
    private final EmbeddedDatabase database = new EmbeddedDatabaseBuilder()
            .generateUniqueName(true).setType(EmbeddedDatabaseType.H2).build();
    private final DataSourceTransactionManager manager = new DataSourceTransactionManager(database);
    private final TransactionTemplate transaction = new TransactionTemplate(manager);
    private final List<String> sent = new ArrayList<>();
    private final EventPublisher publisher = new EventPublisher(new RabbitTemplate() {
        @Override
        public void convertAndSend(String topic, Object message) {
            sent.add(topic + "/" + message);
        }
    }, new ObjectMapper());

    @AfterEach
    void close() {
        database.shutdown();
    }

    @Test
    void publishesInOrderOnlyAfterCommit() {
        transaction.executeWithoutResult(status -> {
            publisher.publishAfterCommit("orders", "created");
            publisher.publishAfterCommit("orders", "paid");
            assertTrue(sent.isEmpty());
        });
        assertEquals(List.of("orders/created", "orders/paid"), sent);
    }

    @Test
    void rolledBackInsertDoesNotAnnounceAnOrder() {
        JdbcTemplate jdbc = new JdbcTemplate(database);
        jdbc.execute("CREATE TABLE orders (id INT PRIMARY KEY)");
        transaction.executeWithoutResult(status -> {
            jdbc.update("INSERT INTO orders VALUES (7)");
            publisher.publishAfterCommit("orders", "7");
            status.setRollbackOnly();
        });
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM orders", Integer.class));
        assertTrue(sent.isEmpty());
    }

    @Test
    void nestedRollbackDiscardsOnlyItsOwnMessages() {
        TransactionTemplate nested = new TransactionTemplate(manager);
        nested.setPropagationBehavior(TransactionDefinition.PROPAGATION_NESTED);
        transaction.executeWithoutResult(outer -> {
            publisher.publishAfterCommit("orders", "outer");
            nested.executeWithoutResult(inner -> {
                publisher.publishAfterCommit("orders", "discard");
                inner.setRollbackOnly();
            });
            nested.executeWithoutResult(inner -> publisher.publishAfterCommit("orders", "keep"));
            assertTrue(sent.isEmpty());
        });
        assertEquals(List.of("orders/outer", "orders/keep"), sent);
    }

    @Test
    void independentCommitSurvivesOuterRollback() {
        TransactionTemplate other = new TransactionTemplate(manager);
        other.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        transaction.executeWithoutResult(outer -> {
            publisher.publishAfterCommit("orders", "outer");
            other.executeWithoutResult(inner -> publisher.publishAfterCommit("orders", "other"));
            assertEquals(List.of("orders/other"), sent);
            outer.setRollbackOnly();
        });
        assertEquals(List.of("orders/other"), sent);
    }

    @Test
    void requiresAnActiveTransactionAndLeavesImmediatePublishAlone() {
        assertThrows(IllegalStateException.class, () -> publisher.publishAfterCommit("orders", "7"));
        publisher.publish("orders", "direct");
        assertEquals(List.of("orders/direct"), sent);
    }
}
