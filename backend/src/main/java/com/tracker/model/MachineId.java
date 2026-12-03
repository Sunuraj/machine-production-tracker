package com.tracker.model;

import java.util.Arrays;
import java.util.List;

/**
 * Fixed set of allowed molding machines.
 */
public enum MachineId {
    IMM_01("IMM-01"),
    IMM_02("IMM-02"),
    IMM_03("IMM-03");

    private final String code;

    MachineId(String code) {
        this.code = code;
    }

    public String getCode() {
        return code;
    }

    public static boolean isValid(String value) {
        if (value == null) {
            return false;
        }
        return Arrays.stream(values()).anyMatch(m -> m.code.equals(value));
    }

    public static List<String> allowedCodes() {
        return Arrays.stream(values()).map(MachineId::getCode).toList();
    }
}
