package com.sarvbiolabs.atlas;

import com.sarvbiolabs.atlas.config.AtlasProperties;
import com.sarvbiolabs.atlas.exception.AtlasException;
import com.sarvbiolabs.atlas.ingest.CanonicalSchema;
import com.sarvbiolabs.atlas.model.Permission;
import com.sarvbiolabs.atlas.model.WorkbookRecord;
import com.sarvbiolabs.atlas.query.DuckDbQueryService;
import com.sarvbiolabs.atlas.repository.WorkbookRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mockito;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AtlasV5UpgradeTest {

    @TempDir
    Path tempDir;

    @Test
    void canonicalSchemaCleansQuotesTyposAndPortStateFallback() {
        assertThat(CanonicalSchema.isWithheldBuyer("'TO THE RODER OF")).isTrue();
        assertThat(CanonicalSchema.isWithheldBuyer("TO ORDER OF BANK")).isTrue();
        assertThat(CanonicalSchema.canonicalizeParty("'TO THE RODER OF'")).isEqualTo("TO THE RODER OF");

        // Address blank -> port fallback
        assertThat(CanonicalSchema.extractIndianState("", "NHAVA SHEVA SEA")).isEqualTo("Maharashtra");
        assertThat(CanonicalSchema.extractIndianState("", "MUNDRA SEA")).isEqualTo("Gujarat");
        assertThat(CanonicalSchema.extractIndianState("", "VIZAG SEA")).isEqualTo("Andhra Pradesh");
        assertThat(CanonicalSchema.extractIndianState("PLOT 12, BADDI INDUSTRIAL AREA", "")).isEqualTo("Himachal Pradesh");
        assertThat(CanonicalSchema.extractIndianState("UNIT 4, PIN 173205", "")).isEqualTo("Himachal Pradesh");
    }

    @Test
    void permissionsExcludeOwnCompanyDataFromSubAdminDefault() {
        Set<Permission> all = Permission.all();
        Set<Permission> subAdmin = Permission.allExceptOwnCompany();
        assertThat(all).contains(Permission.VIEW_OWN_COMPANY_DATA);
        assertThat(subAdmin).doesNotContain(Permission.VIEW_OWN_COMPANY_DATA);
        assertThat(subAdmin).hasSize(all.size() - 1);
    }

    @Test
    void uploadPropertiesDefaultsAreConfigured() {
        AtlasProperties props = new AtlasProperties();
        assertThat(props.getUpload().getMaxFileSizeBytes()).isEqualTo(250L * 1024 * 1024);
        assertThat(props.getUpload().getAllowedExtensions()).contains(".xlsx", ".xlsm", ".csv");
        assertThat(props.getUpload().getMaxBatchFiles()).isEqualTo(10);
        assertThat(props.getUpload().getMaxTotalWorkbooks()).isEqualTo(50);
    }

    @Test
    @SuppressWarnings("unchecked")
    void duckdbProtectionDeduplicationQualityAndDynamicCompetitors() throws Exception {
        Path parquetPath = tempDir.resolve("synthetic_v5.parquet");
        try (Connection conn = DriverManager.getConnection("jdbc:duckdb:");
             Statement st = conn.createStatement()) {
            st.execute("""
                COPY (
                  SELECT * FROM (VALUES
                    ('wb-v5', 1, 'EXPORT', 'CH29', '2026-01-10', '2026-01', 'SB1001', '29397900', 'THIOCOLCHICOSIDE API', 'API',
                     'SARV BIOLABS PRIVATE LIMITED', 'SARV BIOLABS PRIVATE LIMITED', 'BADDI HP',
                     'EUROPHARMA GMBH', 'EUROPHARMA GMBH', 'GERMANY', 'GERMANY', 'Europe', 'Himachal Pradesh', 'DELHI AIR', 'FRANKFURT', 'AIR',
                     10.0, 'KGS', 10.0, 'USD', 2500.0, 25000.0, 2500.0, 25000.0, 210000.0, 2100000.0, 84.0, 0.0, 'CHA1', 'INV1', false),
                    ('wb-v5', 2, 'EXPORT', 'CH29', '2026-01-12', '2026-01', 'SB1002', '29397900', 'THIOCOLCHICOSIDE API', 'API',
                     'ALPHA PHARMA LTD', 'ALPHA PHARMA LTD', '',
                     'EUROPHARMA GMBH', 'EUROPHARMA GMBH', 'GERMANY', 'GERMANY', 'Europe', 'Unknown', 'NHAVA SHEVA SEA', 'HAMBURG', 'SEA',
                     20.0, 'KGS', 20.0, 'USD', 2200.0, 44000.0, 2200.0, 44000.0, 184800.0, 3696000.0, 84.0, 0.0, 'CHA2', 'INV2', false),
                    ('wb-v5', 3, 'EXPORT', 'CH29', '2026-01-12', '2026-01', 'SB1002', '29397900', 'THIOCOLCHICOSIDE API', 'API',
                     'ALPHA PHARMA LTD', 'ALPHA PHARMA LTD', '',
                     'EUROPHARMA GMBH', 'EUROPHARMA GMBH', 'GERMANY', 'GERMANY', 'Europe', 'Unknown', 'NHAVA SHEVA SEA', 'HAMBURG', 'SEA',
                     20.0, 'KGS', 20.0, 'USD', 2200.0, 44000.0, 2200.0, 44000.0, 184800.0, 3696000.0, 84.0, 0.0, 'CHA2', 'INV2', false),
                    ('wb-v5', 4, 'EXPORT', 'CH29', '2026-01-15', '2026-01', 'SB1003', '29397900', 'COLCHICINE USP', 'API',
                     'BETA BIOTECH PVT LTD', 'BETA BIOTECH PVT LTD', '',
                     '''TO THE RODER OF', '''TO THE RODER OF', 'USA', 'UNITED STATES', 'North America', 'Unknown', 'MUNDRA SEA', 'NEWARK', 'SEA',
                     5.0, 'KGS', 5.0, 'USD', 4000.0, 20000.0, 4000.0, 20000.0, 336000.0, 1680000.0, 84.0, 0.0, 'CHA3', 'INV3', false),
                    ('wb-v5', 5, 'EXPORT', 'CH29', '2026-01-18', '2026-01', 'SB1004', '29397900', 'COLCHICINE USP', 'API',
                     'BETA BIOTECH PVT LTD', 'BETA BIOTECH PVT LTD', '',
                     'EUROPHARMA GMBH', 'EUROPHARMA GMBH', 'GERMANY', 'GERMANY', 'Europe', 'Unknown', 'MUNDRA SEA', 'HAMBURG', 'SEA',
                     8.0, 'KGS', 8.0, 'USD', 3800.0, 30400.0, 3800.0, 30400.0, 319200.0, 2553600.0, 84.0, 0.0, 'CHA3', 'INV4', false)
                  ) AS t(
                    workbook_id, row_idx, direction, chapter, record_date, ym, bill_no, hs_code, product_desc, material_class,
                    exporter_raw, exporter_canon, exporter_addr, importer_raw, importer_canon, importer_addr,
                    partner_country, region, exporter_state, indian_port, foreign_port, mode,
                    quantity, unit, qty_kg, currency, unit_rate_fc, total_value_fc, unit_rate_usd, total_value_usd,
                    unit_rate_inr, total_value_inr, exchange_rate_usd, drawback_inr, cha_name, invoice_no, is_withheld_buyer
                  )
                ) TO '""" + parquetPath.toAbsolutePath() + "' (FORMAT PARQUET, COMPRESSION ZSTD)");
        }

        WorkbookRecord wb = new WorkbookRecord(
                "wb-v5", "synthetic.xlsx", "synthetic.xlsx",
                parquetPath.toAbsolutePath().toString(), "hash-v5",
                1024L, 5L, 1, "[]", "[]",
                true, "user-1", "tester", Instant.now()
        );
        WorkbookRepository repo = Mockito.mock(WorkbookRepository.class);
        Mockito.when(repo.findActive()).thenReturn(List.of(wb));
        Mockito.when(repo.findById("wb-v5")).thenReturn(Optional.of(wb));

        DuckDbQueryService svc = new DuckDbQueryService(repo);
        try {
            // 1. Default deduplication ON: 5 raw rows -> 4 unique rows for authorized user
            Map<String, Object> authOverview = svc.queryOverview(Map.of(), "month", true);
            Map<String, Object> authStats = (Map<String, Object>) authOverview.get("stats");
            assertThat(((Number) authStats.get("totalRows")).longValue()).isEqualTo(4L);

            // 2. Unauthorized user: Sarv row excluded silently from general query (4 -> 3 rows)
            Map<String, Object> unauthOverview = svc.queryOverview(Map.of(), "month", false);
            Map<String, Object> unauthStats = (Map<String, Object>) unauthOverview.get("stats");
            assertThat(((Number) unauthStats.get("totalRows")).longValue()).isEqualTo(3L);

            // 3. Unauthorized search for "sarv" throws 403 RESTRICTED_COMPANY_DATA
            assertThatThrownBy(() -> svc.queryDirectory(Map.of("q", "Sarv Biolabs"), "product", false))
                    .isInstanceOf(AtlasException.class)
                    .hasMessageContaining("Restricted");
            assertThatThrownBy(() -> svc.queryRowDetail("wb-v5", 1, false))
                    .isInstanceOf(AtlasException.class)
                    .hasMessageContaining("Restricted");

            // 4. Quality reports auto-cleaned duplicate count & 0 unknown states thanks to port fallback!
            Map<String, Object> quality = svc.queryQuality(Map.of(), true);
            assertThat(((Number) quality.get("duplicateRowCount")).longValue()).isEqualTo(1L);
            assertThat(quality.get("autoCleanedByDefault")).isEqualTo(true);
            assertThat(((Number) quality.get("unknownStateRows")).longValue()).isEqualTo(0L);
            assertThat(((Number) quality.get("withheldBuyerRows")).longValue()).isEqualTo(1L);

            // 5. Dynamic competitor discovery & shared buyers (EUROPHARMA GMBH is shared across exporters)
            Map<String, Object> comps = svc.queryCompetitors(Map.of(), List.of(), false);
            List<String> discovered = (List<String>) comps.get("discoveredExporters");
            assertThat(discovered).contains("ALPHA PHARMA LTD", "BETA BIOTECH PVT LTD");
            assertThat(discovered).noneMatch(s -> s.contains("SARV"));
            List<Map<String, Object>> sharedBuyers = (List<Map<String, Object>>) comps.get("sharedBuyers");
            assertThat(sharedBuyers).isNotEmpty();
            assertThat(sharedBuyers.get(0).get("buyer")).isEqualTo("EUROPHARMA GMBH");
        } finally {
            svc.shutdown();
        }
    }
}
