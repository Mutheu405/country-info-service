package com.loop.assesment.controller;

import com.loop.assesment.dto.CountryRequest;
import com.loop.assesment.model.CountryInfo;
import com.loop.assesment.service.CountryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/countries")
public class CountryController {

    private static final Logger log = LoggerFactory.getLogger(CountryController.class);

    private final CountryService countryService;

    public CountryController(CountryService countryService) {
        this.countryService = countryService;
    }

    /**
     * POST /api/countries
     * Body: { "name": "tanzania" }
     * Converts to sentence case → calls SOAP CountryISOCode → calls SOAP FullCountryInfo → saves to DB
     */
    @PostMapping
    public ResponseEntity<?> addCountry(@RequestBody CountryRequest request) {
        try {
            log.info("POST /api/countries - name={}", request.getName());
            CountryInfo saved = countryService.fetchAndSaveCountry(request.getName());
            return ResponseEntity.status(HttpStatus.CREATED).body(saved);
        } catch (Exception e) {
            log.error("Error fetching country: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * GET /api/countries
     * Returns all stored countries.
     */
    @GetMapping
    public ResponseEntity<List<CountryInfo>> getAllCountries() {
        log.info("GET /api/countries");
        return ResponseEntity.ok(countryService.getAllCountries());
    }

    /**
     * GET /api/countries/{id}
     * Returns a single country by DB id.
     */
    @GetMapping("/{id}")
    public ResponseEntity<?> getCountryById(@PathVariable Long id) {
        log.info("GET /api/countries/{}", id);
        return countryService.getCountryById(id)
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(Map.of("error", "Country not found with id: " + id)));
    }

    /**
     * PUT /api/countries/{id}
     * Updates name, capitalCity, phoneCode, continentCode, currencyISOCode, countrySovereignty.
     */
    @PutMapping("/{id}")
    public ResponseEntity<?> updateCountry(@PathVariable Long id,
                                           @RequestBody CountryInfo updated) {
        try {
            log.info("PUT /api/countries/{}", id);
            CountryInfo result = countryService.updateCountry(id, updated);
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * DELETE /api/countries/{id}
     * Deletes a country and its associated languages.
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteCountry(@PathVariable Long id) {
        try {
            log.info("DELETE /api/countries/{}", id);
            countryService.deleteCountry(id);
            return ResponseEntity.noContent().build();
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(Map.of("error", e.getMessage()));
        }
    }
}

