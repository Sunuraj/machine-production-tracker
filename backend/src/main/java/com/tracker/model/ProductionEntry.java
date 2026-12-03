package com.tracker.model;

/**
 * Domain model representing a single hourly machine production entry.
 */
public class ProductionEntry {

    private String entryId;
    private String machineId;
    private String shiftDate;
    private int hour;
    private int producedQty;
    private int rejectedQty;

    public ProductionEntry() {
    }

    public ProductionEntry(String entryId, String machineId, String shiftDate, int hour, int producedQty, int rejectedQty) {
        this.entryId = entryId;
        this.machineId = machineId;
        this.shiftDate = shiftDate;
        this.hour = hour;
        this.producedQty = producedQty;
        this.rejectedQty = rejectedQty;
    }

    public String getEntryId() {
        return entryId;
    }

    public void setEntryId(String entryId) {
        this.entryId = entryId;
    }

    public String getMachineId() {
        return machineId;
    }

    public void setMachineId(String machineId) {
        this.machineId = machineId;
    }

    public String getShiftDate() {
        return shiftDate;
    }

    public void setShiftDate(String shiftDate) {
        this.shiftDate = shiftDate;
    }

    public int getHour() {
        return hour;
    }

    public void setHour(int hour) {
        this.hour = hour;
    }

    public int getProducedQty() {
        return producedQty;
    }

    public void setProducedQty(int producedQty) {
        this.producedQty = producedQty;
    }

    public int getRejectedQty() {
        return rejectedQty;
    }

    public void setRejectedQty(int rejectedQty) {
        this.rejectedQty = rejectedQty;
    }

    public int getAcceptedQty() {
        return producedQty - rejectedQty;
    }

    public double getRejectPercentage() {
        if (producedQty == 0) {
            return 0.0;
        }
        return Math.round(((double) rejectedQty / producedQty) * 10000.0) / 100.0;
    }
}
