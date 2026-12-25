package com.sarvbiolabs.atlas.ingest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Exact Java 17 port of tools/pack_workbooks.py and src/lib/schema.ts canonicalization rules.
 */
public final class CanonicalSchema {

    private CanonicalSchema() {
    }

    public static final List<String> CANONICAL_COLUMNS = List.of(
            "workbook_id",
            "source_sheet",
            "row_idx",
            "direction",
            "chapter",
            "record_date",
            "ym",
            "hs_code",
            "product_desc",
            "exporter_raw",
            "exporter_canon",
            "exporter_addr",
            "exporter_state",
            "importer_raw",
            "importer_canon",
            "importer_addr",
            "is_withheld_buyer",
            "partner_country",
            "region",
            "indian_port",
            "foreign_port",
            "mode",
            "quantity",
            "unit",
            "qty_kg",
            "material_class",
            "currency",
            "unit_rate_fc",
            "total_value_fc",
            "unit_rate_usd",
            "total_value_usd",
            "unit_rate_inr",
            "total_value_inr",
            "exchange_rate_usd",
            "drawback_inr",
            "bill_no",
            "invoice_no",
            "cha_name"
    );

    public static final Set<String> EXPORT_REQUIRED = Set.of("exporter names", "importer names", "foreign country");
    public static final Set<String> IMPORT_REQUIRED = Set.of("exporter names", "importer names", "origin country");

    private static final Set<String> NA_TOKENS = Set.of("", "n/a", "na", "null", "none", "-", "--", "nil");

    private static final Pattern MULTI_SPACE = Pattern.compile("\\s+");
    private static final Pattern PUNCT_TO_SPACE = Pattern.compile("[.,()]");
    private static final Pattern PVT_LTD = Pattern.compile("\\bPVT\\.?\\s*LTD\\.?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern P_LTD = Pattern.compile("\\bP\\.?\\s*LTD\\.?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern PRIVATE_LTD = Pattern.compile("\\bPRIVATE\\s+LTD\\.?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern LTD = Pattern.compile("\\bLTD\\.?$", Pattern.CASE_INSENSITIVE);
    private static final Pattern LLP = Pattern.compile("\\bL\\.L\\.P\\.?$", Pattern.CASE_INSENSITIVE);

    private static final Pattern WITHHELD_RE = Pattern.compile(
            "^(?:M\\s*/\\s*S\\.?\\s*)?(?:TO[\\s-]+(?:THE[\\s-]+)?(?:ORDER|RODER|ORDR|ODER|OREDR)|(?:THE[\\s-]+)?(?:ORDER|RODER|ORDR|ODER|OREDR)\\s+OF|TO\\s*ORDER)\\b",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern LEADING_TRAILING_QUOTES = Pattern.compile("^[\'\"\u2018\u2019\u201C\u201D`]+|[\'\"\u2018\u2019\u201C\u201D`]+$");
    private static final Pattern PIN_CODE_RE = Pattern.compile("(?<!\\d)([1-8]\\d{2})[\\s-]?(\\d{3})(?!\\d)");

    private static final Pattern DERIVED_SHEET_RE = Pattern.compile(
            "\\b(detail|summary|pivot|thio|colchicine|colc\\d*|hyoscine|hyosicine|country\\s*(wise|hbb|col|thio))\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern ISO_DATE_PREFIX = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}.*");
    private static final Pattern NUMERIC_SERIAL = Pattern.compile("^\\d+(\\.\\d+)?$");

    private static final List<DateTimeFormatter> DATE_FORMATTERS = List.of(
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("dd-MMM-yyyy").toFormatter(Locale.ENGLISH),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d-MMM-yyyy").toFormatter(Locale.ENGLISH),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("dd-MMMM-yyyy").toFormatter(Locale.ENGLISH),
            new DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern("d-MMMM-yyyy").toFormatter(Locale.ENGLISH),
            DateTimeFormatter.ofPattern("dd-MM-yyyy"),
            DateTimeFormatter.ofPattern("d-M-yyyy"),
            DateTimeFormatter.ofPattern("yyyy-MM-dd"),
            DateTimeFormatter.ofPattern("dd/MM/yyyy"),
            DateTimeFormatter.ofPattern("d/M/yyyy"),
            DateTimeFormatter.ofPattern("MM/dd/yyyy"),
            DateTimeFormatter.ofPattern("M/d/yyyy")
    );

    private static final LocalDate EXCEL_EPOCH = LocalDate.of(1899, 12, 30);

    private static final Map<String, String> KNOWN_ENTITY_ALIASES = buildKnownAliases();

    private static Map<String, String> buildKnownAliases() {
        Map<String, String> m = new LinkedHashMap<>();
        m.put("SARV BIO LABS PRIVATE LIMITED", "SARV BIOLABS PRIVATE LIMITED");
        m.put("SARV BIOLABS PVT LTD", "SARV BIOLABS PRIVATE LIMITED");
        m.put("SARV BIOLABS PRIVATE LIMITED", "SARV BIOLABS PRIVATE LIMITED");
        m.put("SARV BIO LABS PVT LTD", "SARV BIOLABS PRIVATE LIMITED");
        m.put("SARV BIO LABS", "SARV BIOLABS PRIVATE LIMITED");
        m.put("SARV BIOLABS", "SARV BIOLABS PRIVATE LIMITED");

        m.put("INDIA GLYCOLS LIMITED", "INDIA GLYCOLS LIMITED (ENATURE)");
        m.put("INDIA GLYCOLS LTD", "INDIA GLYCOLS LIMITED (ENATURE)");
        m.put("INDIA GLYCOLS", "INDIA GLYCOLS LIMITED (ENATURE)");
        m.put("ENATURE", "INDIA GLYCOLS LIMITED (ENATURE)");
        m.put("ENATURE INDIA GLYCOLS", "INDIA GLYCOLS LIMITED (ENATURE)");
        m.put("INDIA GLYCOLS LIMITED ENATURE", "INDIA GLYCOLS LIMITED (ENATURE)");

        m.put("SUMAR BIOTECH LLP", "SUMAR BIOTECH LLP");
        m.put("SMAR BIOTECH LLP", "SUMAR BIOTECH LLP");
        m.put("SUMAR BIOTECH", "SUMAR BIOTECH LLP");

        m.put("HETERO LABS LIMITED", "HETERO LABS LIMITED");
        m.put("HETERO LABS LTD", "HETERO LABS LIMITED");
        m.put("HETERO DRUGS LIMITED", "HETERO DRUGS LIMITED");
        m.put("HETERO DRUGS LTD", "HETERO DRUGS LIMITED");
        m.put("HETERO CHEMICALS", "HETERO CHEMICALS");
        m.put("HETERO HEALTHCARE", "HETERO HEALTHCARE LIMITED");
        m.put("HETERO HEALTHCARE LIMITED", "HETERO HEALTHCARE LIMITED");
        m.put("HETERO HEALTHCARE LTD", "HETERO HEALTHCARE LIMITED");

        m.put("MSN LABORATORIES PRIVATE LIMITED", "MSN LABORATORIES PRIVATE LIMITED");
        m.put("MSN LABORATORIES PVT LTD", "MSN LABORATORIES PRIVATE LIMITED");
        m.put("MSN PHARMACHEM", "MSN PHARMACHEM PRIVATE LIMITED");
        m.put("MSN PHARMACHEM PRIVATE LIMITED", "MSN PHARMACHEM PRIVATE LIMITED");
        m.put("MSN PHARMACHEM PVT LTD", "MSN PHARMACHEM PRIVATE LIMITED");
        m.put("MSN LIFE SCIENCES", "MSN LIFE SCIENCES PRIVATE LIMITED");
        m.put("MSN LIFE SCIENCES PRIVATE LIMITED", "MSN LIFE SCIENCES PRIVATE LIMITED");
        m.put("MSN LIFE SCIENCES PVT LTD", "MSN LIFE SCIENCES PRIVATE LIMITED");
        m.put("MSN ORGANICS", "MSN ORGANICS PRIVATE LIMITED");
        m.put("MSN ORGANICS PRIVATE LIMITED", "MSN ORGANICS PRIVATE LIMITED");
        m.put("MSN ORGANICS PVT LTD", "MSN ORGANICS PRIVATE LIMITED");
        return Map.copyOf(m);
    }

    private static final String[][] STATE_KEYWORDS = {
            {"ANDHRA PRADESH", "Andhra Pradesh"},
            {"ARUNACHAL PRADESH", "Arunachal Pradesh"},
            {"HIMACHAL PRADESH", "Himachal Pradesh"},
            {"MADHYA PRADESH", "Madhya Pradesh"},
            {"UTTAR PRADESH", "Uttar Pradesh"},
            {"WEST BENGAL", "West Bengal"},
            {"TAMIL NADU", "Tamil Nadu"},
            {"TAMILNADU", "Tamil Nadu"},
            {"JAMMU AND KASHMIR", "Jammu & Kashmir"},
            {"JAMMU & KASHMIR", "Jammu & Kashmir"},
            {"ANDAMAN AND NICOBAR", "Andaman & Nicobar Islands"},
            {"DADRA AND NAGAR HAVELI", "Dadra & Nagar Haveli and Daman & Diu"},
            {"DAMAN AND DIU", "Dadra & Nagar Haveli and Daman & Diu"},
            {"DAMAN", "Dadra & Nagar Haveli and Daman & Diu"},
            {"SILVASSA", "Dadra & Nagar Haveli and Daman & Diu"},

            {"MAHARASHTRA", "Maharashtra"},
            {"GUJARAT", "Gujarat"},
            {"TELANGANA", "Telangana"},
            {"KARNATAKA", "Karnataka"},
            {"UTTARAKHAND", "Uttarakhand"},
            {"UTTARANCHAL", "Uttarakhand"},
            {"PUNJAB", "Punjab"},
            {"HARYANA", "Haryana"},
            {"RAJASTHAN", "Rajasthan"},
            {"KERALA", "Kerala"},
            {"ODISHA", "Odisha"},
            {"ORISSA", "Odisha"},
            {"BIHAR", "Bihar"},
            {"JHARKHAND", "Jharkhand"},
            {"CHHATTISGARH", "Chhattisgarh"},
            {"ASSAM", "Assam"},
            {"GOA", "Goa"},
            {"TRIPURA", "Tripura"},
            {"MEGHALAYA", "Meghalaya"},
            {"MANIPUR", "Manipur"},
            {"NAGALAND", "Nagaland"},
            {"MIZORAM", "Mizoram"},
            {"SIKKIM", "Sikkim"},
            {"NEW DELHI", "Delhi"},
            {"DELHI", "Delhi"},
            {"CHANDIGARH", "Chandigarh"},
            {"PUDUCHERRY", "Puducherry"},
            {"PONDICHERRY", "Puducherry"},
            {"LADAKH", "Ladakh"},
            {"LAKSHADWEEP", "Lakshadweep"},

            {"MUMBAI", "Maharashtra"},
            {"NAVI MUMBAI", "Maharashtra"},
            {"THANE", "Maharashtra"},
            {"PUNE", "Maharashtra"},
            {"AURANGABAD", "Maharashtra"},
            {"NASHIK", "Maharashtra"},
            {"HYDERABAD", "Telangana"},
            {"SECUNDERABAD", "Telangana"},
            {"MEDCHAL", "Telangana"},
            {"SANGAREDDY", "Telangana"},
            {"AHMEDABAD", "Gujarat"},
            {"VADODARA", "Gujarat"},
            {"BARODA", "Gujarat"},
            {"SURAT", "Gujarat"},
            {"ANKLESHWAR", "Gujarat"},
            {"VAPI", "Gujarat"},
            {"BHARUCH", "Gujarat"},
            {"BENGALURU", "Karnataka"},
            {"BANGALORE", "Karnataka"},
            {"CHENNAI", "Tamil Nadu"},
            {"COIMBATORE", "Tamil Nadu"},
            {"VISAKHAPATNAM", "Andhra Pradesh"},
            {"VIZAG", "Andhra Pradesh"},
            {"VIJAYAWADA", "Andhra Pradesh"},
            {"KOLKATA", "West Bengal"},
            {"BADDI", "Himachal Pradesh"},
            {"SOLAN", "Himachal Pradesh"},
            {"PAONTA SAHIB", "Himachal Pradesh"},
            {"DEHRADUN", "Uttarakhand"},
            {"HARIDWAR", "Uttarakhand"},
            {"KASHIPUR", "Uttarakhand"},
            {"RUDRAPUR", "Uttarakhand"},
            {"ROORKEE", "Uttarakhand"},
            {"GURUGRAM", "Haryana"},
            {"GURGAON", "Haryana"},
            {"FARIDABAD", "Haryana"},
            {"PANCHKULA", "Haryana"},
            {"NOIDA", "Uttar Pradesh"},
            {"GHAZIABAD", "Uttar Pradesh"},
            {"LUCKNOW", "Uttar Pradesh"},
            {"KANPUR", "Uttar Pradesh"},
            {"LUDHIANA", "Punjab"},
            {"MOHALI", "Punjab"},
            {"AMRITSAR", "Punjab"},
            {"DERABASSI", "Punjab"},
            {"INDORE", "Madhya Pradesh"},
            {"BHOPAL", "Madhya Pradesh"},
            {"JAIPUR", "Rajasthan"},
            {"BHIWADI", "Rajasthan"},
            {"KOCHI", "Kerala"},
            {"COCHIN", "Kerala"}
    };

    private static final List<String> IMPURITY_KEYWORDS = List.of(
            "IMPURIT",
            "WORKING STD",
            "REF STD",
            "REFERENCE STD",
            "REFERENCE STANDARD",
            "ANALYTICAL STD",
            "LAB USE",
            "FOR R&D",
            "R & D",
            "SAMPLE",
            "FOC",
            "FREE OF COST",
            "NO COMMERCIAL VALUE"
    );

    private static final List<String> INTERMEDIATE_KEYWORDS = List.of(
            "INTERMEDIATE",
            "FR179642",
            "KB1-",
            "10 DAB",
            "10-DAB",
            "7-TROC",
            "7,10 DI TROC",
            "PODOPHYLLOTOXIN",
            "HYDROXY BENZYL"
    );

    private static final Set<String> IMPURITY_UNITS = Set.of(
            "MGS", "MG", "NOS", "PCS", "UNT", "VLS", "VIAL", "VIALS", "AMP", "BOT"
    );

    public static String cleanStr(Object val) {
        if (val == null) {
            return "";
        }
        String s;
        if (val instanceof BigDecimal bd) {
            s = bd.stripTrailingZeros().toPlainString();
        } else {
            s = String.valueOf(val).replace('\u00A0', ' ').replace("\u200B", "").trim();
            s = LEADING_TRAILING_QUOTES.matcher(s).replaceAll("").trim();
        }
        if (s.isEmpty() || NA_TOKENS.contains(s.toLowerCase(Locale.ROOT))) {
            return "";
        }
        return MULTI_SPACE.matcher(s).replaceAll(" ");
    }

    public static Double cleanNum(Object val) {
        if (val == null) {
            return null;
        }
        if (val instanceof BigDecimal bd) {
            double d = bd.doubleValue();
            return Double.isFinite(d) ? d : null;
        }
        if (val instanceof Number n) {
            double d = n.doubleValue();
            return Double.isFinite(d) ? d : null;
        }
        String s = String.valueOf(val).trim().replace(",", "");
        if (s.isEmpty() || NA_TOKENS.contains(s.toLowerCase(Locale.ROOT))) {
            return null;
        }
        try {
            double d = Double.parseDouble(s);
            return Double.isFinite(d) ? d : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static String parseDate(Object cellVal) {
        if (cellVal == null) {
            return "";
        }
        if (cellVal instanceof LocalDate ld) {
            return ld.format(DateTimeFormatter.ISO_LOCAL_DATE);
        }
        if (cellVal instanceof LocalDateTime ldt) {
            return ldt.toLocalDate().format(DateTimeFormatter.ISO_LOCAL_DATE);
        }
        if (cellVal instanceof Number n) {
            return excelSerialToIso(n.doubleValue());
        }
        String s = String.valueOf(cellVal).trim();
        if (s.isEmpty() || NA_TOKENS.contains(s.toLowerCase(Locale.ROOT))) {
            return "";
        }
        if (ISO_DATE_PREFIX.matcher(s).matches()) {
            return s.substring(0, 10);
        }
        if (NUMERIC_SERIAL.matcher(s).matches()) {
            try {
                double serial = Double.parseDouble(s);
                if (serial >= 20000 && serial <= 80000) {
                    return excelSerialToIso(serial);
                }
            } catch (NumberFormatException ignored) {
                // Fall through
            }
        }
        for (DateTimeFormatter fmt : DATE_FORMATTERS) {
            try {
                return LocalDate.parse(s, fmt).format(DateTimeFormatter.ISO_LOCAL_DATE);
            } catch (DateTimeParseException ignored) {
                // Try next format
            }
        }
        return "";
    }

    private static String excelSerialToIso(double serial) {
        if (!Double.isFinite(serial) || serial < 1 || serial > 100000) {
            return "";
        }
        long days = (long) Math.floor(serial);
        return EXCEL_EPOCH.plusDays(days).format(DateTimeFormatter.ISO_LOCAL_DATE);
    }

    public static String canonicalizeParty(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String cleaned = raw.trim().replaceAll("^['\"`\\s]+|['\"`\\s]+$", "");
        String s = MULTI_SPACE.matcher(cleaned.toUpperCase(Locale.ROOT)).replaceAll(" ");
        if (s.isEmpty()) {
            return "";
        }

        String strippedPunct = MULTI_SPACE.matcher(PUNCT_TO_SPACE.matcher(s).replaceAll(" ")).replaceAll(" ").trim();
        String direct = KNOWN_ENTITY_ALIASES.get(strippedPunct);
        if (direct != null) {
            return direct;
        }

        s = PVT_LTD.matcher(s).replaceAll("PRIVATE LIMITED");
        s = P_LTD.matcher(s).replaceAll("PRIVATE LIMITED");
        s = PRIVATE_LTD.matcher(s).replaceAll("PRIVATE LIMITED");
        s = LTD.matcher(s).replaceAll("LIMITED");
        s = LLP.matcher(s).replaceAll("LLP");
        s = MULTI_SPACE.matcher(s).replaceAll(" ").trim();

        String normalizedKey = MULTI_SPACE.matcher(PUNCT_TO_SPACE.matcher(s).replaceAll(" ")).replaceAll(" ").trim();
        String mapped = KNOWN_ENTITY_ALIASES.get(normalizedKey);
        return mapped != null ? mapped : s;
    }

    public static boolean isWithheldBuyer(String raw) {
        if (raw == null || raw.isBlank()) {
            return true;
        }
        String cleaned = LEADING_TRAILING_QUOTES.matcher(raw.trim()).replaceAll("").trim();
        if (cleaned.isEmpty() || NA_TOKENS.contains(cleaned.toLowerCase(Locale.ROOT))) {
            return true;
        }
        return WITHHELD_RE.matcher(cleaned).find();
    }

    private static final String[][] EXTRA_PHARMA_HUBS = {
            {"BOISAR", "Maharashtra"}, {"TARAPUR", "Maharashtra"}, {"WALUJ", "Maharashtra"},
            {"NAGPUR", "Maharashtra"}, {"AHMEDNAGAR", "Maharashtra"}, {"AMBERNATH", "Maharashtra"},
            {"DOMBIVLI", "Maharashtra"}, {"PANVEL", "Maharashtra"}, {"ROHA", "Maharashtra"},
            {"PANOLI", "Gujarat"}, {"DAHEJ", "Gujarat"}, {"VALSAD", "Gujarat"},
            {"SANAND", "Gujarat"}, {"RAJKOT", "Gujarat"}, {"MORBI", "Gujarat"},
            {"SARIGAM", "Gujarat"}, {"JAMNAGAR", "Gujarat"}, {"BHARUCH", "Gujarat"},
            {"PITHAMPUR", "Madhya Pradesh"}, {"DEWAS", "Madhya Pradesh"}, {"MANDIDEEP", "Madhya Pradesh"},
            {"NEEMRANA", "Rajasthan"}, {"BHIWADI", "Rajasthan"}, {"ALWAR", "Rajasthan"},
            {"PARWANOO", "Himachal Pradesh"}, {"NALAGARH", "Himachal Pradesh"},
            {"KALA AMB", "Himachal Pradesh"}, {"PAONTA SAHIB", "Himachal Pradesh"}, {"UNA", "Himachal Pradesh"},
            {"JEEDIMETLA", "Telangana"}, {"BOLARUM", "Telangana"}, {"PATANCHERU", "Telangana"},
            {"PASHAMYLARAM", "Telangana"}, {"KAZIPALLI", "Telangana"}, {"BONTHAPALLY", "Telangana"},
            {"SANGAREDDY", "Telangana"}, {"MEDCHAL", "Telangana"}, {"SHAMIRPET", "Telangana"},
            {"GUMMIDIPOONDI", "Tamil Nadu"}, {"HOSUR", "Tamil Nadu"}, {"SIPCOT", "Tamil Nadu"},
            {"MADURAI", "Tamil Nadu"}, {"CUDDALORE", "Tamil Nadu"},
            {"MYSURU", "Karnataka"}, {"MYSORE", "Karnataka"}, {"MANGALURU", "Karnataka"}, {"MANGALORE", "Karnataka"},
            {"PEENYA", "Karnataka"}, {"JIGANI", "Karnataka"}, {"BOMMASANDRA", "Karnataka"}
    };

    private static final String[][] PORT_STATE_KEYWORDS = {
            {"NHAVA SHEVA", "Maharashtra"}, {"JNPT", "Maharashtra"}, {"SAHAR", "Maharashtra"},
            {"MUMBAI", "Maharashtra"}, {"BOMBAY", "Maharashtra"}, {"PUNE", "Maharashtra"},
            {"NAGPUR", "Maharashtra"}, {"TALEGAON", "Maharashtra"}, {"JAIGARH", "Maharashtra"},
            {"INNSA", "Maharashtra"}, {"INBOM", "Maharashtra"}, {"INPNQ", "Maharashtra"},
            {"MUNDRA", "Gujarat"}, {"HAZIRA", "Gujarat"}, {"PIPAVAV", "Gujarat"},
            {"KANDLA", "Gujarat"}, {"AHMEDABAD", "Gujarat"}, {"ANKLESHWAR", "Gujarat"},
            {"SURAT", "Gujarat"}, {"VADODARA", "Gujarat"}, {"SACHIN", "Gujarat"},
            {"SANAND", "Gujarat"}, {"KHODIYAR", "Gujarat"}, {"DAHEJ", "Gujarat"},
            {"INMUN", "Gujarat"}, {"INAMD", "Gujarat"},
            {"TUGHLAKABAD", "Delhi"}, {"IGI", "Delhi"}, {"PATPARGANJ", "Delhi"},
            {"DELHI", "Delhi"}, {"INDEL", "Delhi"}, {"INTKD", "Delhi"},
            {"FARIDABAD", "Haryana"}, {"GURGAON", "Haryana"}, {"GURUGRAM", "Haryana"},
            {"GARHI HARSARU", "Haryana"}, {"SONIPAT", "Haryana"}, {"PANIPAT", "Haryana"},
            {"DADRI", "Uttar Pradesh"}, {"NOIDA", "Uttar Pradesh"}, {"KANPUR", "Uttar Pradesh"},
            {"LUCKNOW", "Uttar Pradesh"}, {"MORADABAD", "Uttar Pradesh"}, {"LONI", "Uttar Pradesh"},
            {"CHENNAI", "Tamil Nadu"}, {"ENNORE", "Tamil Nadu"}, {"TUTICORIN", "Tamil Nadu"},
            {"KATTUPALLI", "Tamil Nadu"}, {"COIMBATORE", "Tamil Nadu"}, {"TIRUPUR", "Tamil Nadu"},
            {"INMAA", "Tamil Nadu"}, {"INTUT", "Tamil Nadu"},
            {"KRISHNAPATNAM", "Andhra Pradesh"}, {"VIZAG", "Andhra Pradesh"},
            {"VISAKHAPATNAM", "Andhra Pradesh"}, {"KAKINADA", "Andhra Pradesh"},
            {"GANGAVARAM", "Andhra Pradesh"}, {"INVTZ", "Andhra Pradesh"},
            {"HYDERABAD", "Telangana"}, {"SANATHNAGAR", "Telangana"}, {"INHYD", "Telangana"},
            {"BENGALURU", "Karnataka"}, {"BANGALORE", "Karnataka"}, {"WHITEFIELD", "Karnataka"},
            {"MANGALORE", "Karnataka"}, {"MANGALURU", "Karnataka"}, {"INBLR", "Karnataka"},
            {"KOLKATA", "West Bengal"}, {"HALDIA", "West Bengal"}, {"CALCUTTA", "West Bengal"}, {"INCCU", "West Bengal"},
            {"COCHIN", "Kerala"}, {"KOCHI", "Kerala"}, {"VALLARPADAM", "Kerala"},
            {"TRIVANDRUM", "Kerala"}, {"CALICUT", "Kerala"},
            {"PITHAMPUR", "Madhya Pradesh"}, {"INDORE", "Madhya Pradesh"}, {"MANDIDEEP", "Madhya Pradesh"},
            {"LUDHIANA", "Punjab"}, {"SAHNEWAL", "Punjab"}, {"AMRITSAR", "Punjab"},
            {"CHANDIGARH", "Chandigarh"}, {"BADDI", "Himachal Pradesh"},
            {"JAIPUR", "Rajasthan"}, {"JODHPUR", "Rajasthan"}, {"KOTA", "Rajasthan"}, {"BHIWADI", "Rajasthan"},
            {"PARADIP", "Odisha"}, {"DHAMRA", "Odisha"}, {"BHUBANESWAR", "Odisha"},
            {"MORMUGAO", "Goa"}, {"GOA", "Goa"}, {"PANJIM", "Goa"}
    };

    public static String extractIndianState(String addr) {
        return extractIndianState(addr, null);
    }

    public static String extractIndianState(String addr, String indianPort) {
        if (addr != null && !addr.isBlank()) {
            String upper = (addr.length() > 1024 ? addr.substring(0, 1024) : addr).toUpperCase(Locale.ROOT);

            for (String[] pair : STATE_KEYWORDS) {
                if (containsWholePhrase(upper, pair[0])) {
                    return pair[1];
                }
            }
            for (String[] pair : EXTRA_PHARMA_HUBS) {
                if (containsWholePhrase(upper, pair[0])) {
                    return pair[1];
                }
            }

            java.util.regex.Matcher pm = PIN_CODE_RE.matcher(upper);
            while (pm.find()) {
                int prefix3 = Integer.parseInt(pm.group(1));
                String mapped3 = stateFromPinPrefix3(prefix3);
                if (mapped3 != null) {
                    return mapped3;
                }
                int prefix2 = prefix3 / 10;
                String mapped2 = stateFromPinPrefix(prefix2);
                if (mapped2 != null) {
                    return mapped2;
                }
            }
        }

        if (indianPort != null && !indianPort.isBlank()) {
            String upperPort = indianPort.toUpperCase(Locale.ROOT);
            for (String[] pair : PORT_STATE_KEYWORDS) {
                if (upperPort.contains(pair[0])) {
                    return pair[1];
                }
            }
        }

        return "State unknown";
    }

    private static String stateFromPinPrefix3(int prefix3) {
        if (prefix3 == 403) return "Goa";
        if (prefix3 == 605) return "Puducherry";
        if (prefix3 == 396) return "Dadra & Nagar Haveli and Daman & Diu";
        if ((prefix3 >= 814 && prefix3 <= 816) || (prefix3 >= 825 && prefix3 <= 829) || (prefix3 >= 831 && prefix3 <= 835)) {
            return "Jharkhand";
        }
        return null;
    }

    private static boolean isWordChar(char c) {
        return (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9');
    }

    private static boolean containsWholePhrase(String haystack, String needle) {
        int start = 0;
        int limit = haystack.length() - needle.length();
        while (start <= limit) {
            int idx = haystack.indexOf(needle, start);
            if (idx == -1) {
                return false;
            }
            boolean beforeOk = idx == 0 || !isWordChar(haystack.charAt(idx - 1));
            int afterIdx = idx + needle.length();
            boolean afterOk = afterIdx == haystack.length() || !isWordChar(haystack.charAt(afterIdx));
            if (beforeOk && afterOk) {
                return true;
            }
            start = idx + 1;
        }
        return false;
    }

    private static String stateFromPinPrefix(int prefix2) {
        if (prefix2 == 11) return "Delhi";
        if (prefix2 == 12 || prefix2 == 13) return "Haryana";
        if (prefix2 == 14 || prefix2 == 15) return "Punjab";
        if (prefix2 == 16) return "Chandigarh";
        if (prefix2 == 17) return "Himachal Pradesh";
        if (prefix2 == 18 || prefix2 == 19) return "Jammu & Kashmir";
        if (prefix2 == 24 || prefix2 == 26) return "Uttarakhand";
        if (prefix2 >= 20 && prefix2 <= 28) return "Uttar Pradesh";
        if (prefix2 >= 30 && prefix2 <= 34) return "Rajasthan";
        if (prefix2 >= 36 && prefix2 <= 39) return "Gujarat";
        if (prefix2 >= 40 && prefix2 <= 44) return "Maharashtra";
        if (prefix2 >= 45 && prefix2 <= 48) return "Madhya Pradesh";
        if (prefix2 == 49) return "Chhattisgarh";
        if (prefix2 == 50) return "Telangana";
        if (prefix2 >= 51 && prefix2 <= 53) return "Andhra Pradesh";
        if (prefix2 >= 56 && prefix2 <= 59) return "Karnataka";
        if (prefix2 >= 60 && prefix2 <= 64) return "Tamil Nadu";
        if (prefix2 >= 67 && prefix2 <= 69) return "Kerala";
        if (prefix2 >= 70 && prefix2 <= 74) return "West Bengal";
        if (prefix2 >= 75 && prefix2 <= 77) return "Odisha";
        if (prefix2 == 78) return "Assam";
        if (prefix2 >= 80 && prefix2 <= 85) return "Bihar";
        return null;
    }

    public static Double normalizeUnitKg(Double qty, String unit) {
        if (qty == null || !Double.isFinite(qty)) {
            return null;
        }
        String u = unit == null ? "" : unit.trim().toUpperCase(Locale.ROOT);
        if (u.equals("KGS") || u.equals("KG") || u.equals("KILOGRAM") || u.equals("KILOGRAMS")) {
            return qty;
        }
        if (u.equals("GMS") || u.equals("GM") || u.equals("G") || u.equals("GRAM") || u.equals("GRAMS")) {
            return qty / 1000.0;
        }
        if (u.equals("MT") || u.equals("MTS") || u.equals("TON") || u.equals("TONS") || u.equals("TONNE") || u.equals("TONNES")) {
            return qty * 1000.0;
        }
        return null;
    }

    public static String classifyMaterial(String desc, String unit) {
        String d = desc == null ? "" : desc.toUpperCase(Locale.ROOT);
        String u = unit == null ? "" : unit.trim().toUpperCase(Locale.ROOT);

        for (String kw : IMPURITY_KEYWORDS) {
            if (d.contains(kw)) {
                return "IMPURITY_STD";
            }
        }
        for (String kw : INTERMEDIATE_KEYWORDS) {
            if (d.contains(kw)) {
                return "INTERMEDIATE";
            }
        }
        if (IMPURITY_UNITS.contains(u)) {
            return "IMPURITY_STD";
        }
        return "API";
    }

    public static boolean isFullRawExportSchema(Set<String> headersNorm, Integer maxRow) {
        if (headersNorm == null || !headersNorm.containsAll(EXPORT_REQUIRED)) {
            return false;
        }
        boolean hasRich = headersNorm.contains("hs code")
                || headersNorm.contains("bill no.")
                || headersNorm.contains("exporter address & state");
        return (headersNorm.size() >= 14 && hasRich) || (maxRow != null && maxRow >= 5000);
    }

    public static boolean isWorkingSheet(
            String name,
            Set<String> headersNorm,
            Integer maxRow,
            boolean workbookHasFullRaw
    ) {
        String low = name == null ? "" : name.trim().toLowerCase(Locale.ROOT);
        if (low.equals("sheet2") || DERIVED_SHEET_RE.matcher(low).find()) {
            return true;
        }
        if (headersNorm == null || (!headersNorm.containsAll(EXPORT_REQUIRED) && !headersNorm.containsAll(IMPORT_REQUIRED))) {
            return true;
        }
        if (workbookHasFullRaw && headersNorm.containsAll(EXPORT_REQUIRED)) {
            boolean hasRich = headersNorm.contains("hs code") || headersNorm.contains("bill no.");
            if (!hasRich && headersNorm.size() < 12 && (maxRow == null || maxRow < 2000)) {
                return true;
            }
        }
        return false;
    }

    public static String getCompetitorGroup(String canonicalName) {
        if (canonicalName == null || canonicalName.isBlank()) {
            return canonicalName == null ? "" : canonicalName;
        }
        String upper = canonicalName.trim().toUpperCase(Locale.ROOT);
        if (upper.contains("SARV BIOLABS")) {
            return "SARV BIOLABS PRIVATE LIMITED";
        }
        if (upper.matches(".*\\bHETERO\\b.*")) {
            return "HETERO GROUP";
        }
        if (upper.matches(".*\\bMSN\\b.*")) {
            return "MSN GROUP";
        }
        if (upper.matches(".*\\bOMNIGEN\\b.*") || upper.startsWith("OMNIGEN")) {
            return "OMNIGEN";
        }
        return canonicalName;
    }

    public static boolean isSarvParty(String canonicalName) {
        if (canonicalName == null || canonicalName.isBlank()) {
            return false;
        }
        String upper = canonicalName.trim().toUpperCase(Locale.ROOT);
        return upper.contains("SARV BIOLABS") || upper.equals("SARV");
    }
}
