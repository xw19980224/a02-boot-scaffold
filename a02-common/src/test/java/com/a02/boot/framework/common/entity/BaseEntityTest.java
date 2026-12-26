package com.a02.boot.framework.common.entity;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BaseEntityTest {

    static class Report extends BaseEntity {
    }

    @Test
    void inheritedAuditFieldsRoundTripWithoutADatabaseStarter() throws IOException {
        var mapper = new ObjectMapper();
        var report = new Report();
        report.setCreateBy("alice");
        report.setVersion(3);

        var json = mapper.writeValueAsBytes(report);
        var copy = mapper.readValue(json, Report.class);

        assertEquals("alice", copy.getCreateBy());
        assertEquals(3, copy.getVersion());
    }
}
