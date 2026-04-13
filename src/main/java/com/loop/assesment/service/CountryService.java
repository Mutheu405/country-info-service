package com.loop.assesment.service;

import com.loop.assesment.model.CountryInfo;
import com.loop.assesment.repository.CountryInfoRepository;
import com.loop.assesment.soap.SoapClientService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class CountryService {

    private static final Logger log = LoggerFactory.getLogger(CountryService.class);

    private final SoapClientService soapClientService;
    private final CountryInfoRepository countryInfoRepository;

    public CountryService(SoapClientService soapClientService,
                          CountryInfoRepository countryInfoRepository) {
        this.soapClientService = soapClientService;
        this.countryInfoRepository = countryInfoRepository;
    }

    /**
     * Converts name to sentence case, fetches ISO code via SOAP,
     * then fetches full country info via SOAP, and persists to DB.
     * Idempotent: if the country already exists in DB it is returned as-is.
     */
    @Transactional
    public CountryInfo fetchAndSaveCountry(String rawName) {
        // Step 1 – sentence case  e.g. "kenya" → "Kenya"
        String name = toSentenceCase(rawName);
        log.info("Fetching country info for: {}", name);

        // Step 2 – CountryISOCode SOAP call
        String isoCode = soapClientService.getCountryISOCode(name);
        if (isoCode == null || isoCode.isBlank()) {
            throw new RuntimeException("Country not found or SOAP returned empty ISO code for: " + name);
        }
        log.info("Received ISO code: {}", isoCode);

        // Step 3 – Idempotency: return existing record if already saved
        return countryInfoRepository.findByIsoCode(isoCode).orElseGet(() -> {
            // Step 4 – FullCountryInfo SOAP call (only when not yet in DB)
            CountryInfo countryInfo = soapClientService.getFullCountryInfo(isoCode);
            log.info("Received full info for: {}", countryInfo.getName());
            // Step 5 – Persist
            return countryInfoRepository.save(countryInfo);
        });
    }

    public List<CountryInfo> getAllCountries() {
        return countryInfoRepository.findAll();
    }

    public Optional<CountryInfo> getCountryById(Long id) {
        return countryInfoRepository.findById(id);
    }

    @Transactional
    public CountryInfo updateCountry(Long id, CountryInfo updated) {
        CountryInfo existing = countryInfoRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Country not found with id: " + id));

        existing.setName(updated.getName());
        existing.setCapitalCity(updated.getCapitalCity());
        existing.setPhoneCode(updated.getPhoneCode());
        existing.setContinentCode(updated.getContinentCode());
        existing.setCurrencyISOCode(updated.getCurrencyISOCode());
        existing.setCountrySovereignty(updated.getCountrySovereignty());

        return countryInfoRepository.save(existing);
    }

    @Transactional
    public void deleteCountry(Long id) {
        if (!countryInfoRepository.existsById(id)) {
            throw new RuntimeException("Country not found with id: " + id);
        }
        countryInfoRepository.deleteById(id);
        log.info("Deleted country with id: {}", id);
    }

    // ── Helpers ───────────────────────────────────────────────────────────

    /**
     * Converts a string to title case so every word is capitalised:
     *   "kenya"        → "Kenya"
     *   "KENYA"        → "Kenya"
     *   "south africa" → "South Africa"
     *   "SOUTH AFRICA" → "South Africa"
     */
    private String toSentenceCase(String input) {
        if (input == null || input.isBlank()) return input;
        String[] words = input.trim().split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (String word : words) {
            if (!sb.isEmpty()) sb.append(" ");
            sb.append(Character.toUpperCase(word.charAt(0)))
              .append(word.substring(1).toLowerCase());
        }
        return sb.toString();
    }
}

