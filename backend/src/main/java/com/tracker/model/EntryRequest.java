package com.tracker.model;

/**
 * Request payload for creating or updating a production entry.
 * Uses boxed Integer fields so missing JSON fields are caught as null during validation.
 */
public class EntryRequest {

    private String machineId;
    private String shiftDate;
    private Integer hour;
    private Integer producedQty;
    private Integer rejectedQty;

    public EntryRequest() {
    }

    public EntryRequest(String machineId, String shiftDate, Integer hour, Integer producedQty, Integer rejectedQty) {
        this.machineId = machineId;
        this.shiftDate = shiftDate;
        this.hour = hour;
        this.producedQty = producedQty;
        this.rejectedQty = rejectedQty;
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

    public Integer getHour() {
        return hour;
    }

    public void setHour(Integer hour) {
        this.hour = hour;
    }

    public Integer getProducedQty() {
        return producedQty;
    }

    public void setProducedQty(Integer producedQty) {
        this.producedQty = producedQty;
    }

    public Integer getRejectedQty() {
        return rejectedQty;
    }

    public void setRejectedQty(Integer rejectedQty) {
        this.rejectedQty = rejectedQty;
    }
}
