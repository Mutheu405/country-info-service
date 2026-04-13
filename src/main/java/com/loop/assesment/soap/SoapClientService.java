package com.loop.assesment.soap;

import com.loop.assesment.model.CountryInfo;
import com.loop.assesment.model.Language;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.http.*;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Recover;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.w3c.dom.*;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Sends raw SOAP 1.1 requests to the CountryInfoService.
 *
 * Resilience pattern:
 *   - @Retryable  – retries up to 3 times with 2 s exponential back-off
 *   - @Recover    – returns a safe fallback if all retries fail
 *   - @Cacheable  – caches successful responses to avoid redundant SOAP calls
 *   - Timeouts    – configured in RestTemplate (connect 5 s / read 10 s)
 */
@Service
public class SoapClientService {

    private static final Logger log = LoggerFactory.getLogger(SoapClientService.class);

    private static final String SOAP_ENDPOINT =
            "http://webservices.oorsprong.org/websamples.countryinfo/CountryInfoService.wso";

    private final RestTemplate restTemplate;

    public SoapClientService(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    // ── CountryISOCode ────────────────────────────────────────────────────

    /**
     * Calls CountryISOCode(sCountryName).
     * Retries up to 3 times on any exception; result is cached by country name.
     */
    @Cacheable(value = "isoCodeCache", key = "#countryName")
    @Retryable(retryFor = Exception.class, maxAttempts = 3,
               backoff = @Backoff(delay = 2000, multiplier = 2))
    public String getCountryISOCode(String countryName) {
        log.info("SOAP call → CountryISOCode({})", countryName);
        // SOAP 1.2 envelope (confirmed from SoapUI project file)
        String body = """
                <?xml version="1.0" encoding="utf-8"?>
                <soap:Envelope xmlns:soap="http://www.w3.org/2003/05/soap-envelope"
                               xmlns:web="http://www.oorsprong.org/websamples.countryinfo">
                  <soap:Header/>
                  <soap:Body>
                    <web:CountryISOCode>
                      <web:sCountryName>%s</web:sCountryName>
                    </web:CountryISOCode>
                  </soap:Body>
                </soap:Envelope>
                """.formatted(countryName);

        String response = post(body);
        log.debug("CountryISOCode raw response: {}", response);
        return extractTagValue(response, "CountryISOCodeResult");
    }

    /** Fallback when all retries for getCountryISOCode fail. */
    @Recover
    public String recoverISOCode(Exception e, String countryName) {
        log.error("All retries failed for CountryISOCode({}): {}", countryName, e.getMessage());
        throw new RuntimeException("SOAP service unavailable. Could not fetch ISO code for: " + countryName, e);
    }

    // ── FullCountryInfo ───────────────────────────────────────────────────

    /**
     * Calls FullCountryInfo(sCountryISOCode).
     * Retries up to 3 times with exponential back-off.
     * NOTE: NOT cached — this returns a transient JPA entity that must be
     * saved first; caching is handled at the service layer (idempotency check).
     */
    @Retryable(retryFor = Exception.class, maxAttempts = 3,
               backoff = @Backoff(delay = 2000, multiplier = 2))
    public CountryInfo getFullCountryInfo(String isoCode) {
        log.info("SOAP call → FullCountryInfo({})", isoCode);
        // SOAP 1.2 envelope (confirmed from SoapUI project file)
        String body = """
                <?xml version="1.0" encoding="utf-8"?>
                <soap:Envelope xmlns:soap="http://www.w3.org/2003/05/soap-envelope"
                               xmlns:web="http://www.oorsprong.org/websamples.countryinfo">
                  <soap:Header/>
                  <soap:Body>
                    <web:FullCountryInfo>
                      <web:sCountryISOCode>%s</web:sCountryISOCode>
                    </web:FullCountryInfo>
                  </soap:Body>
                </soap:Envelope>
                """.formatted(isoCode);

        String response = post(body);
        log.debug("FullCountryInfo raw response: {}", response);
        return parseCountryInfo(response);
    }

    /** Fallback when all retries for getFullCountryInfo fail. */
    @Recover
    public CountryInfo recoverFullCountryInfo(Exception e, String isoCode) {
        log.error("All retries failed for FullCountryInfo({}): {}", isoCode, e.getMessage());
        throw new RuntimeException("SOAP service unavailable. Could not fetch country info for ISO: " + isoCode, e);
    }

    // ── Private helpers ───────────────────────────────────────────────────

    private String post(String soapBody) {
        HttpHeaders headers = new HttpHeaders();
        // SOAP 1.2 requires application/soap+xml (not text/xml which is SOAP 1.1)
        headers.setContentType(MediaType.valueOf("application/soap+xml; charset=utf-8"));
        headers.set(HttpHeaders.ACCEPT, "application/soap+xml");
        ResponseEntity<String> response = restTemplate.exchange(
                SOAP_ENDPOINT, HttpMethod.POST,
                new HttpEntity<>(soapBody, headers), String.class);
        return response.getBody();
    }

    private String extractTagValue(String xml, String tag) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            Document doc = factory.newDocumentBuilder()
                    .parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));
            NodeList nodes = doc.getElementsByTagNameNS("*", tag);
            if (nodes.getLength() > 0) return nodes.item(0).getTextContent().trim();
        } catch (Exception e) {
            log.error("Failed to extract <{}> from SOAP response", tag, e);
        }
        return null;
    }

    private CountryInfo parseCountryInfo(String xml) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            Document doc = factory.newDocumentBuilder()
                    .parse(new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)));

            CountryInfo info = new CountryInfo();
            info.setIsoCode(getFirst(doc, "sISOCode"));
            info.setName(getFirst(doc, "sName"));
            info.setCapitalCity(getFirst(doc, "sCapitalCity"));
            info.setPhoneCode(getFirst(doc, "sPhoneCode"));
            info.setContinentCode(getFirst(doc, "sContinentCode"));
            info.setCurrencyISOCode(getFirst(doc, "sCurrencyISOCode"));
            info.setCountrySovereignty(getFirst(doc, "sCountrySovereignty"));

            List<Language> languages = new ArrayList<>();
            NodeList langNodes = doc.getElementsByTagNameNS("*", "tLanguage");
            for (int i = 0; i < langNodes.getLength(); i++) {
                Element el = (Element) langNodes.item(i);
                Language lang = new Language();
                lang.setIsoCode(childText(el, "sISOCode"));
                lang.setName(childText(el, "sName"));
                lang.setCountryInfo(info);
                languages.add(lang);
            }
            info.setLanguages(languages);
            return info;
        } catch (Exception e) {
            throw new RuntimeException("Failed to parse FullCountryInfo SOAP response", e);
        }
    }

    private String getFirst(Document doc, String tag) {
        NodeList nodes = doc.getElementsByTagNameNS("*", tag);
        return nodes.getLength() > 0 ? nodes.item(0).getTextContent().trim() : null;
    }

    private String childText(Element parent, String tag) {
        NodeList nodes = parent.getElementsByTagNameNS("*", tag);
        return nodes.getLength() > 0 ? nodes.item(0).getTextContent().trim() : null;
    }
}

