/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package com.divudi.core.entity.web;

import com.divudi.core.data.web.ComponentDataType;
import com.divudi.core.data.web.ComponentPresentationType;
import com.divudi.core.data.web.TemplateComponentType;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.inward.PatientFormEntry;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Lob;
import javax.persistence.ManyToOne;
import javax.persistence.Temporal;
import javax.persistence.Transient;

/**
 *
 * @author Chamuditha Siritunga
 */
@Entity
public class CaptureComponent implements Serializable {

    private static final long serialVersionUID = 1L;
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;
    @Lob
    private String description;
    @Enumerated(EnumType.STRING)
    private TemplateComponentType type;
    @ManyToOne
    private CaptureComponent parent;

    @Enumerated(EnumType.STRING)
    private ComponentPresentationType componentPresentationType;

    @Enumerated(EnumType.STRING)
    private ComponentDataType componentDataType;

    @ManyToOne
    private DesignComponent designComponent;

    private Double doubleValue;
    private Long longValue;
    private Integer intValue;
    private String shortTextValue;
    @Lob
    private String longTextValue;
    private Integer ratingIntValue;
    private Byte[] byteArrayValue;
    private Boolean booleanValue;

    @ManyToOne
    private Item itemValue;

    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    private Date dateValue;

    private String placeholder;
    @javax.persistence.Column(name = "min_value")
    private Double minValue;
    @javax.persistence.Column(name = "max_value")
    private Double maxValue;
    private Double stepSize;
    private Integer maxRating;
    private String onLabel;
    private String offLabel;
    @Lob
    private String editHtml;
    @Lob
    private String viewHtml;

    // Snapshot of the field definition at fill time (#27576)
    private String code;
    private Integer orderNo;
    private Boolean required;
    private String sectionTitle;
    private String unit;
    private Integer decimalPlaces;
    private Integer maxLength;
    private String repeatGroup;
    private Integer rowIndex;
    @Lob
    private String calculationScript;
    private String encounterTarget;
    @Lob
    private String choicesSnapshot;

    @Transient
    private List<String> selectedValues;

    @ManyToOne
    private PatientFormEntry patientFormEntry;

    //Created properties
    @ManyToOne
    private WebUser creater;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    private Date createdAt;

    //Retiring properties
    private boolean retired;
    @ManyToOne
    private WebUser retirer;
    @Temporal(javax.persistence.TemporalType.TIMESTAMP)
    private Date retiredAt;
    private String retireComments;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    @Override
    public int hashCode() {
        int hash = 0;
        hash += (id != null ? id.hashCode() : 0);
        return hash;
    }

    @Override
    public boolean equals(Object object) {
        // TODO: Warning - this method won't work in the case the id fields are not set
        if (!(object instanceof CaptureComponent)) {
            return false;
        }
        CaptureComponent other = (CaptureComponent) object;
        if ((this.id == null && other.id != null) || (this.id != null && !this.id.equals(other.id))) {
            return false;
        }
        return true;
    }

    @Override
    public String toString() {
        return "com.divudi.bean.web.CaptureComponent[ id=" + id + " ]";
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public TemplateComponentType getType() {
        return type;
    }

    public void setType(TemplateComponentType type) {
        this.type = type;
    }

    public CaptureComponent getParent() {
        return parent;
    }

    public void setParent(CaptureComponent parent) {
        this.parent = parent;
    }

    public DesignComponent getDesignComponent() {
        return designComponent;
    }

    public void setDesignComponent(DesignComponent designComponent) {
        this.designComponent = designComponent;
    }

    public ComponentPresentationType getComponentPresentationType() {
        return componentPresentationType;
    }

    public void setComponentPresentationType(ComponentPresentationType componentPresentationType) {
        this.componentPresentationType = componentPresentationType;
    }

    public ComponentDataType getComponentDataType() {
        return componentDataType;
    }

    public void setComponentDataType(ComponentDataType componentDataType) {
        this.componentDataType = componentDataType;
    }

    public Double getDoubleValue() {
        return doubleValue;
    }

    public void setDoubleValue(Double doubleValue) {
        this.doubleValue = doubleValue;
    }

    public Long getLongValue() {
        return longValue;
    }

    public void setLongValue(Long longValue) {
        this.longValue = longValue;
    }

    public Integer getIntValue() {
        return intValue;
    }

    public void setIntValue(Integer intValue) {
        this.intValue = intValue;
    }

    public String getShortTextValue() {
        return shortTextValue;
    }

    public void setShortTextValue(String shortTextValue) {
        this.shortTextValue = shortTextValue;
    }

    public String getLongTextValue() {
        return longTextValue;
    }

    public void setLongTextValue(String longTextValue) {
        this.longTextValue = longTextValue;
    }

    public Integer getRatingIntValue() {
        return ratingIntValue;
    }

    public void setRatingIntValue(Integer ratingIntValue) {
        this.ratingIntValue = ratingIntValue;
    }

    public Byte[] getByteArrayValue() {
        return byteArrayValue;
    }

    public void setByteArrayValue(Byte[] byteArrayValue) {
        this.byteArrayValue = byteArrayValue;
    }

    public Boolean getBooleanValue() {
        return booleanValue;
    }

    public void setBooleanValue(Boolean booleanValue) {
        this.booleanValue = booleanValue;
    }

    public Date getDateValue() {
        return dateValue;
    }

    public void setDateValue(Date dateValue) {
        this.dateValue = dateValue;
    }

    public Item getItemValue() {
        return itemValue;
    }

    public void setItemValue(Item itemValue) {
        this.itemValue = itemValue;
    }

    public PatientFormEntry getPatientFormEntry() {
        return patientFormEntry;
    }

    public void setPatientFormEntry(PatientFormEntry patientFormEntry) {
        this.patientFormEntry = patientFormEntry;
    }

    public WebUser getCreater() {
        return creater;
    }

    public void setCreater(WebUser creater) {
        this.creater = creater;
    }

    public Date getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Date createdAt) {
        this.createdAt = createdAt;
    }

    public boolean isRetired() {
        return retired;
    }

    public void setRetired(boolean retired) {
        this.retired = retired;
    }

    public WebUser getRetirer() {
        return retirer;
    }

    public void setRetirer(WebUser retirer) {
        this.retirer = retirer;
    }

    public Date getRetiredAt() {
        return retiredAt;
    }

    public void setRetiredAt(Date retiredAt) {
        this.retiredAt = retiredAt;
    }

    public String getRetireComments() {
        return retireComments;
    }

    public void setRetireComments(String retireComments) {
        this.retireComments = retireComments;
    }

    public String getPlaceholder() {
        return placeholder;
    }

    public void setPlaceholder(String placeholder) {
        this.placeholder = placeholder;
    }

    public Double getMinValue() {
        return minValue;
    }

    public void setMinValue(Double minValue) {
        this.minValue = minValue;
    }

    public Double getMaxValue() {
        return maxValue;
    }

    public void setMaxValue(Double maxValue) {
        this.maxValue = maxValue;
    }

    public Double getStepSize() {
        return stepSize;
    }

    public void setStepSize(Double stepSize) {
        this.stepSize = stepSize;
    }

    public Integer getMaxRating() {
        return maxRating;
    }

    public void setMaxRating(Integer maxRating) {
        this.maxRating = maxRating;
    }

    public String getOnLabel() {
        return onLabel;
    }

    public void setOnLabel(String onLabel) {
        this.onLabel = onLabel;
    }

    public String getOffLabel() {
        return offLabel;
    }

    public void setOffLabel(String offLabel) {
        this.offLabel = offLabel;
    }

    public String getEditHtml() {
        return editHtml;
    }

    public void setEditHtml(String editHtml) {
        this.editHtml = editHtml;
    }

    public String getViewHtml() {
        return viewHtml;
    }

    public void setViewHtml(String viewHtml) {
        this.viewHtml = viewHtml;
    }

    private static final String MULTI_SELECT_DELIMITER = "|";
    private static final String MULTI_SELECT_DELIMITER_REGEX = "\\|";

    public List<String> getSelectedValues() {
        if (selectedValues == null) {
            if (longTextValue != null && !longTextValue.trim().isEmpty()) {
                selectedValues = new ArrayList<>(Arrays.asList(longTextValue.split(MULTI_SELECT_DELIMITER_REGEX)));
            } else {
                selectedValues = new ArrayList<>();
            }
        }
        return selectedValues;
    }

    public void setSelectedValues(List<String> selectedValues) {
        this.selectedValues = selectedValues;
        if (selectedValues == null || selectedValues.isEmpty()) {
            this.longTextValue = null;
        } else {
            this.longTextValue = selectedValues.stream().collect(Collectors.joining(MULTI_SELECT_DELIMITER));
        }
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public Integer getOrderNo() {
        return orderNo;
    }

    public void setOrderNo(Integer orderNo) {
        this.orderNo = orderNo;
    }

    public Boolean getRequired() {
        return required;
    }

    public void setRequired(Boolean required) {
        this.required = required;
    }

    public String getSectionTitle() {
        return sectionTitle;
    }

    public void setSectionTitle(String sectionTitle) {
        this.sectionTitle = sectionTitle;
    }

    public String getUnit() {
        return unit;
    }

    public void setUnit(String unit) {
        this.unit = unit;
    }

    public Integer getDecimalPlaces() {
        return decimalPlaces;
    }

    public void setDecimalPlaces(Integer decimalPlaces) {
        this.decimalPlaces = decimalPlaces;
    }

    public Integer getMaxLength() {
        return maxLength;
    }

    public void setMaxLength(Integer maxLength) {
        this.maxLength = maxLength;
    }

    public String getRepeatGroup() {
        return repeatGroup;
    }

    public void setRepeatGroup(String repeatGroup) {
        this.repeatGroup = repeatGroup;
    }

    public Integer getRowIndex() {
        return rowIndex;
    }

    public void setRowIndex(Integer rowIndex) {
        this.rowIndex = rowIndex;
    }

    public String getCalculationScript() {
        return calculationScript;
    }

    public void setCalculationScript(String calculationScript) {
        this.calculationScript = calculationScript;
    }

    public String getEncounterTarget() {
        return encounterTarget;
    }

    public void setEncounterTarget(String encounterTarget) {
        this.encounterTarget = encounterTarget;
    }

    public String getChoicesSnapshot() {
        return choicesSnapshot;
    }

    public void setChoicesSnapshot(String choicesSnapshot) {
        this.choicesSnapshot = choicesSnapshot;
    }

}
