package com.loop.assesment;

import com.loop.assesment.repository.CountryInfoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Integration tests — use H2 in-memory DB (see src/test/resources/application.properties).
 * SOAP calls hit the REAL external service (internet required to run tests).
 * Proves the full end-to-end integration works correctly.
 */
@SpringBootTest
@AutoConfigureMockMvc
class AssesmentApplicationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CountryInfoRepository countryInfoRepository;

    @BeforeEach
    void setUp() {
        // Clean DB before each test so tests are independent
        countryInfoRepository.deleteAll();
    }

    // ── 1. Context loads ──────────────────────────────────────────────────────

    @Test
    void contextLoads() {
        // Verifies the Spring context starts correctly with H2 (no MySQL needed)
    }

    // ── 2. POST /api/countries ────────────────────────────────────────────────

    @Test
    void addCountry_shouldReturn201AndCountryData() throws Exception {
        mockMvc.perform(post("/api/countries")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Kenya\"}"))
                .andDo(print())   // ← prints full request + response to console
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.isoCode", is("KE")))
                .andExpect(jsonPath("$.name", is("Kenya")))
                .andExpect(jsonPath("$.capitalCity", is("Nairobi")))
                .andExpect(jsonPath("$.phoneCode", is("254")))
                .andExpect(jsonPath("$.continentCode", is("AF")))
                .andExpect(jsonPath("$.currencyISOCode", is("KES")))
                .andExpect(jsonPath("$.languages", hasSize(greaterThanOrEqualTo(1))))
                .andExpect(jsonPath("$.languages[0].name", is("Swahili")));
    }

    @Test
    void addCountry_lowercaseInput_shouldBeTitleCasedAndFetchCorrectly() throws Exception {
        // "kenya" must be converted to "Kenya" before SOAP call
        mockMvc.perform(post("/api/countries")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"kenya\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.isoCode", is("KE")))
                .andExpect(jsonPath("$.name", is("Kenya")));
    }

    @Test
    void addCountry_duplicate_shouldReturn201WithSameRecord() throws Exception {
        // First request — calls SOAP + saves to DB
        mockMvc.perform(post("/api/countries")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Kenya\"}"))
                .andExpect(status().isCreated());

        // Second request — same country, must return existing DB record (no duplicate SOAP call)
        mockMvc.perform(post("/api/countries")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Kenya\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.isoCode", is("KE")));
    }

    // ── 3. GET /api/countries ─────────────────────────────────────────────────

    @Test
    void getAllCountries_empty_shouldReturnEmptyList() throws Exception {
        mockMvc.perform(get("/api/countries"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));
    }

    @Test
    void getAllCountries_afterSave_shouldReturnList() throws Exception {
        mockMvc.perform(post("/api/countries")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Kenya\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/countries"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].name", is("Kenya")));
    }

    // ── 4. GET /api/countries/{id} ────────────────────────────────────────────

    @Test
    void getCountryById_shouldReturnCountry() throws Exception {
        mockMvc.perform(post("/api/countries")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Kenya\"}"))
                .andExpect(status().isCreated());

        long id = countryInfoRepository.findAll().get(0).getId();

        mockMvc.perform(get("/api/countries/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isoCode", is("KE")))
                .andExpect(jsonPath("$.capitalCity", is("Nairobi")));
    }

    @Test
    void getCountryById_notFound_shouldReturn404() throws Exception {
        mockMvc.perform(get("/api/countries/9999"))
                .andExpect(status().isNotFound());
    }

    // ── 5. PUT /api/countries/{id} ────────────────────────────────────────────

    @Test
    void updateCountry_shouldReturn200WithUpdatedData() throws Exception {
        mockMvc.perform(post("/api/countries")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Kenya\"}"))
                .andExpect(status().isCreated());

        long id = countryInfoRepository.findAll().get(0).getId();

        mockMvc.perform(put("/api/countries/" + id)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Kenya Updated",
                                  "capitalCity": "Nairobi",
                                  "phoneCode": "254",
                                  "continentCode": "AF",
                                  "currencyISOCode": "KES",
                                  "countrySovereignty": "Independent State"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name", is("Kenya Updated")));
    }

    @Test
    void updateCountry_notFound_shouldReturn404() throws Exception {
        mockMvc.perform(put("/api/countries/9999")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Test\"}"))
                .andExpect(status().isNotFound());
    }

    // ── 6. DELETE /api/countries/{id} ─────────────────────────────────────────

    @Test
    void deleteCountry_shouldReturn204() throws Exception {
        mockMvc.perform(post("/api/countries")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Kenya\"}"))
                .andExpect(status().isCreated());

        long id = countryInfoRepository.findAll().get(0).getId();

        mockMvc.perform(delete("/api/countries/" + id))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/countries/" + id))
                .andExpect(status().isNotFound());
    }

    @Test
    void deleteCountry_notFound_shouldReturn404() throws Exception {
        mockMvc.perform(delete("/api/countries/9999"))
                .andExpect(status().isNotFound());
    }

    // ── 7. Actuator health ────────────────────────────────────────────────────

    @Test
    void actuatorHealth_shouldReturnUp() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("UP")));
    }
}
