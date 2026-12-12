package com.smartbill.common.util;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Indian states and union territories with their two-digit GST state codes (the first two digits of
 * a GSTIN). Used to decide intra-state (CGST + SGST) versus inter-state (IGST) supply.
 */
public final class IndianStates {

    private static final Map<String, String> CODE_TO_NAME;
    private static final Map<String, String> NAME_TO_CODE;

    static {
        Map<String, String> states = new LinkedHashMap<>();
        states.put("01", "Jammu and Kashmir");
        states.put("02", "Himachal Pradesh");
        states.put("03", "Punjab");
        states.put("04", "Chandigarh");
        states.put("05", "Uttarakhand");
        states.put("06", "Haryana");
        states.put("07", "Delhi");
        states.put("08", "Rajasthan");
        states.put("09", "Uttar Pradesh");
        states.put("10", "Bihar");
        states.put("11", "Sikkim");
        states.put("12", "Arunachal Pradesh");
        states.put("13", "Nagaland");
        states.put("14", "Manipur");
        states.put("15", "Mizoram");
        states.put("16", "Tripura");
        states.put("17", "Meghalaya");
        states.put("18", "Assam");
        states.put("19", "West Bengal");
        states.put("20", "Jharkhand");
        states.put("21", "Odisha");
        states.put("22", "Chhattisgarh");
        states.put("23", "Madhya Pradesh");
        states.put("24", "Gujarat");
        states.put("26", "Dadra and Nagar Haveli and Daman and Diu");
        states.put("27", "Maharashtra");
        states.put("29", "Karnataka");
        states.put("30", "Goa");
        states.put("31", "Lakshadweep");
        states.put("32", "Kerala");
        states.put("33", "Tamil Nadu");
        states.put("34", "Puducherry");
        states.put("35", "Andaman and Nicobar Islands");
        states.put("36", "Telangana");
        states.put("37", "Andhra Pradesh");
        states.put("38", "Ladakh");
        CODE_TO_NAME = Collections.unmodifiableMap(states);
        Map<String, String> byName = new LinkedHashMap<>();
        states.forEach((code, name) -> byName.put(normalise(name), code));
        byName.put(normalise("Orissa"), "21");
        byName.put(normalise("Pondicherry"), "34");
        byName.put(normalise("New Delhi"), "07");
        byName.put(normalise("NCT of Delhi"), "07");
        byName.put(normalise("Jammu & Kashmir"), "01");
        byName.put(normalise("Andaman & Nicobar Islands"), "35");
        NAME_TO_CODE = Collections.unmodifiableMap(byName);
    }

    private IndianStates() {
    }

    public static Map<String, String> all() {
        return CODE_TO_NAME;
    }

    public static Optional<String> codeForName(String stateName) {
        return stateName == null ? Optional.empty() : Optional.ofNullable(NAME_TO_CODE.get(normalise(stateName)));
    }

    public static Optional<String> nameForCode(String code) {
        return code == null ? Optional.empty() : Optional.ofNullable(CODE_TO_NAME.get(code.trim()));
    }

    /** State code embedded in a GSTIN, if it is a known code. */
    public static Optional<String> codeFromGstin(String gstin) {
        if (gstin == null || gstin.length() < 2) {
            return Optional.empty();
        }
        String code = gstin.substring(0, 2);
        return CODE_TO_NAME.containsKey(code) ? Optional.of(code) : Optional.empty();
    }

    private static String normalise(String name) {
        return name.trim().toLowerCase(Locale.ROOT).replace("&", "and").replaceAll("[^a-z]", "");
    }
}
