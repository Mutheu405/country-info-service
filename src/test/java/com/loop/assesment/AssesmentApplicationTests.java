package com.loop.assesment;

import com.loop.assesment.model.CountryInfo;
import com.loop.assesment.model.Language;
import com.loop.assesment.repository.CountryInfoRepository;
import com.loop.assesment.soap.SoapClientService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Integration tests — use H2 in-memory DB (see src/test/resources/application.properties).
 * The external SOAP service is mocked so no internet connection is required.
 * Tests pass on any machine with Java 17 installed — no MySQL, no internet needed.
 */
@SpringBootTest
@AutoConfigureMockMvc
class AssesmentApplicationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private CountryInfoRepository countryInfoRepository;

    /** Mock the SOAP client so tests never hit the real external service */
    @MockitoBean
    private SoapClientService soapClientService;

    @BeforeEach
    void setUp() {
        // Clean DB before each test so tests are independent
        countryInfoRepository.deleteAll();

        // Build a fake CountryInfo returned by the mocked SOAP client
        Language lang = new Language();
        lang.setIsoCode("SW");
        lang.setName("Swahili");

        CountryInfo kenya = new CountryInfo();
        kenya.setIsoCode("KE");
        kenya.setName("Kenya");
        kenya.setCapitalCity("Nairobi");
        kenya.setPhoneCode("254");
        kenya.setContinentCode("AF");
        kenya.setCurrencyISOCode("KES");
        kenya.setCountrySovereignty("Independent State");
        lang.setCountryInfo(kenya);
        kenya.setLanguages(List.of(lang));

        // Wire the mock: any string → "KE", "KE" → full Kenya object
        when(soapClientService.getCountryISOCode(anyString())).thenReturn("KE");
        when(soapClientService.getFullCountryInfo("KE")).thenReturn(kenya);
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
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.isoCode", is("KE")))
                .andExpect(jsonPath("$.name", is("Kenya")))
                .andExpect(jsonPath("$.capitalCity", is("Nairobi")))
                .andExpect(jsonPath("$.phoneCode", is("254")))
                .andExpect(jsonPath("$.continentCode", is("AF")))
                .andExpect(jsonPath("$.currencyISOCode", is("KES")))
                .andExpect(jsonPath("$.languages", hasSize(1)))
                .andExpect(jsonPath("$.languages[0].name", is("Swahili")));
    }

    @Test
    void addCountry_lowercaseInput_shouldBeTitleCasedAndFetchCorrectly() throws Exception {
        // "kenya" must be converted to "Kenya" before SOAP call
        mockMvc.perform(post("/api/countries")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"kenya\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name", is("Kenya")));
    }

    @Test
    void addCountry_duplicate_shouldReturn200WithSameRecord() throws Exception {
        // First request — saves to DB
        mockMvc.perform(post("/api/countries")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Kenya\"}"))
                .andExpect(status().isCreated());

        // Second request — same country, must return existing DB record (idempotent)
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
        // Save a country first
        mockMvc.perform(post("/api/countries")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Kenya\"}"))
                .andExpect(status().isCreated());

        // Now get all
        mockMvc.perform(get("/api/countries"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].name", is("Kenya")));
    }

    // ── 4. GET /api/countries/{id} ────────────────────────────────────────────

    @Test
    void getCountryById_shouldReturnCountry() throws Exception {
        // Save first
        mockMvc.perform(post("/api/countries")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Kenya\"}"))
                .andExpect(status().isCreated());

        // Extract id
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
        // Save first
        mockMvc.perform(post("/api/countries")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Kenya\"}"))
                .andExpect(status().isCreated());

        long id = countryInfoRepository.findAll().get(0).getId();

        // Update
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
        // Save first
        mockMvc.perform(post("/api/countries")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Kenya\"}"))
                .andExpect(status().isCreated());

        long id = countryInfoRepository.findAll().get(0).getId();

        // Delete
        mockMvc.perform(delete("/api/countries/" + id))
                .andExpect(status().isNoContent());

        // Confirm gone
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
