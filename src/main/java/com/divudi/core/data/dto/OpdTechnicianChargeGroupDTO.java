package com.divudi.core.data.dto;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * One technician's rows on the OPD Technician Charge Report (issue #26817), with the
 * fee value subtotal.
 */
public class OpdTechnicianChargeGroupDTO implements Serializable {

    private static final long serialVersionUID = 1L;

    private final String technicianName;
    private final List<OpdTechnicianChargeRowDTO> rows = new ArrayList<>();
    private double feeTotal;

    public OpdTechnicianChargeGroupDTO(String technicianName) {
        this.technicianName = technicianName;
    }

    public void add(OpdTechnicianChargeRowDTO row) {
        rows.add(row);
        feeTotal += row.getFeeValue();
    }

    public String getTechnicianName() {
        return technicianName;
    }

    public List<OpdTechnicianChargeRowDTO> getRows() {
        return rows;
    }

    public double getFeeTotal() {
        return feeTotal;
    }
}
