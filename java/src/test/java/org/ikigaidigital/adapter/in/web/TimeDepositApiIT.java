package org.ikigaidigital.adapter.in.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** End to end through HTTP against a real PostgreSQL, using the seed data from the Flyway migrations. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class TimeDepositApiIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    MockMvc mvc;

    @Test
    void listsDepositsThenAppliesInterest() throws Exception {
        mvc.perform(get("/time-deposits"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(5))
            .andExpect(jsonPath("$[0].id").value(1))
            .andExpect(jsonPath("$[0].planType").value("basic"))
            .andExpect(jsonPath("$[0].balance").value(12000.0))
            .andExpect(jsonPath("$[0].days").value(45))
            .andExpect(jsonPath("$[0].withdrawals.length()").value(2))
            .andExpect(jsonPath("$[0].withdrawals[0].date").value("2024-03-01"))
            .andExpect(jsonPath("$[1].withdrawals").isEmpty());

        mvc.perform(post("/time-deposits/update-balances")).andExpect(status().isNoContent());

        mvc.perform(get("/time-deposits"))
            .andExpect(jsonPath("$[0].balance").value(12010.0))   // basic
            .andExpect(jsonPath("$[1].balance").value(5012.5))    // student, under a year
            .andExpect(jsonPath("$[2].balance").value(25104.17))  // premium, after day 45
            .andExpect(jsonPath("$[3].balance").value(3000.0))    // student, over a year
            .andExpect(jsonPath("$[4].balance").value(1000.0));   // first 30 days
    }

    @Test
    void servesTheOpenApiContractAndSwaggerUi() throws Exception {
        mvc.perform(get("/openapi.yaml")).andExpect(status().isOk());
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
    }
}
