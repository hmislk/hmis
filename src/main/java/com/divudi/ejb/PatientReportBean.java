/*
* Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.ejb;

import com.divudi.bean.common.EnumController;
import com.divudi.core.data.InvestigationItemType;
import com.divudi.core.data.InvestigationItemValueType;
import com.divudi.core.entity.Patient;
import com.divudi.core.entity.lab.Antibiotic;
import com.divudi.core.entity.lab.Investigation;
import com.divudi.core.entity.lab.InvestigationItem;
import com.divudi.core.entity.lab.InvestigationItemValueFlag;
import com.divudi.core.entity.lab.PatientInvestigation;
import com.divudi.core.entity.WebUser;
import com.divudi.core.entity.lab.PatientReport;
import com.divudi.core.entity.lab.PatientReportGroup;
import com.divudi.core.facade.PatientReportGroupFacade;
import com.divudi.core.entity.lab.PatientReportItemValue;
import com.divudi.core.entity.lab.ReportItem;
import com.divudi.core.facade.AntibioticFacade;
import com.divudi.core.facade.InvestigationFacade;
import com.divudi.core.facade.InvestigationItemFacade;
import com.divudi.core.facade.InvestigationItemValueFlagFacade;
import com.divudi.core.facade.PatientFacade;
import com.divudi.core.facade.PatientReportFacade;
import com.divudi.core.facade.PatientReportItemValueFacade;
import com.divudi.core.util.CommonFunctions;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.ejb.EJB;
import javax.enterprise.context.ApplicationScoped;
import javax.inject.Inject;
import javax.inject.Named;

/**
 *
 * @author Buddhika
 */
@Named
@ApplicationScoped
public class PatientReportBean {

    @EJB
    private InvestigationItemFacade ixItemFacade;
    @EJB
    private PatientReportItemValueFacade ptRivFacade;
    @EJB
    private PatientReportGroupFacade patientReportGroupFacade;
    @EJB
    private PatientReportFacade prFacade;
    @EJB
    PatientFacade patientFacade;
    
    @Inject
    EnumController enumController;

    public PatientReport patientReportFromPatientIx(PatientInvestigation pi) {
        String sql;
        PatientReport r;
        if (pi == null) {
            return null;
        }
        if (pi.getId() == null || pi.getId() == 0) {
            return null;
        }
        sql = "Select r from PatientReport r where r.retired=false and r.patientInvestigation.id = " + pi.getId();
        r = getPrFacade().findFirstByJpql(sql);
        if (r == null) {
            r = new PatientReport();
            r.setCreatedAt(new Date());
            r.setItem(pi.getInvestigation());
            r.setPatientInvestigation(pi);
            getPrFacade().create(r);
        }
        return r;
    }

    public PatientReport newPatientReportFromPatientIx(PatientInvestigation pi, Investigation ix) {
        PatientReport r;
        if (pi == null) {
            return null;
        }
        if (pi.getId() == null || pi.getId() == 0) {
            return null;
        }
        r = new PatientReport();
        r.setCreatedAt(new Date());
        r.setItem(ix);
        r.setPatientInvestigation(pi);
        getPrFacade().create(r);
        return r;
    }

    public List<InvestigationItem> getInvestigationItemsForInvestigation(Investigation ix) {
        List<InvestigationItem> ii;
        if (ix == null || ix.getId() == null) {
            ii = null;
        } else {
            String sql;
            sql = "select ii from InvestigationItem ii where ii.retired = false and ii.item.id = " + ix.getId() + " order by ii.cssTop, ii.cssLeft ";
            ii = getIxItemFacade().findByJpql(sql);
        }
        if (ii == null) {
            ii = new ArrayList<>();
        }
        return ii;
    }

//    Label,
//    Value,
//    Calculation,
//    Flag,
//    List,
    public List<InvestigationItem> getInvestigationItemsOfValueTypeForInvestigation(Investigation ix) {
        List<InvestigationItem> ii;
        if (ix == null || ix.getId() == null) {
            ii = null;
        } else {
            String sql;
            sql = "select ii from InvestigationItem ii where ii.retired = false and ii.ixItemType = com.divudi.core.data.InvestigationItemType.Value and ii.item.id = " + ix.getId() + " order by ii.cssTop, ii.cssLeft ";
            //////// // System.out.println(sql);
            ii = getIxItemFacade().findByJpql(sql);
            //////// // System.out.println("ii is " + ii + " and the cou");
        }
        if (ii == null) {
            ii = new ArrayList<>();
        }
        return ii;
    }

    public Double getDefaultDoubleValue(InvestigationItem item, Patient patient) {
        //TODO: Create Logic
        return 0.0;
    }

    public String getDefaultVarcharValue(InvestigationItem item, Patient patient) {
        //TODO: Create Logic
        return "";
    }

    public String getDefaultMemoValue(InvestigationItem item, Patient patient) {
        String defaultValue = "";
        if(item==null){
            return defaultValue;
        }
        if(item.getHtmltext()!=null){
            defaultValue=item.getHtmltext();
        }
        return defaultValue;
    }

    public byte[] getDefaultImageValue(InvestigationItem item, Patient patient) {
        //TODO: Create Logic
        return null;
    }
    
    public void addPatientReportItemValuesForReport(PatientReport ptReport) {
        String jpql = "";
        Investigation temIx = (Investigation) ptReport.getItem();

        for (ReportItem ii : new ArrayList<>(temIx.getReportItems())) {

            PatientReportItemValue val = null;
            Patient currentReportPatient = patientFacade.findWithoutCache(ptReport.getPatientInvestigation().getPatient().getId());
            List<InvestigationItemType> availableList = enumController.getAvailbleInvestigationItemType();
            
            if(availableList.contains(ii.getIxItemType()) && ii.isRetired() == false ){
                if (ptReport.getId() == null || ptReport.getId() == 0) {
                    
                    val = new PatientReportItemValue();
                    
                    if (ii.getIxItemValueType() == InvestigationItemValueType.Varchar) {
                        val.setStrValue(getDefaultVarcharValue((InvestigationItem) ii, currentReportPatient));
                    } else if (ii.getIxItemValueType() == InvestigationItemValueType.Memo) {
                        val.setLobValue(getDefaultMemoValue((InvestigationItem) ii, currentReportPatient));
                    } else if (ii.getIxItemValueType() == InvestigationItemValueType.Double) {
                        val.setDoubleValue(getDefaultDoubleValue((InvestigationItem) ii, currentReportPatient));
                    } else if (ii.getIxItemValueType() == InvestigationItemValueType.Image) {
                        val.setBaImage(getDefaultImageValue((InvestigationItem) ii, currentReportPatient));
                    }
                    
                    val.setInvestigationItem((InvestigationItem) ii);
                    val.setPatient(currentReportPatient);
                    val.setPatientEncounter(ptReport.getPatientInvestigation().getEncounter());
                    val.setPatientReport(ptReport);

                } else {
                    HashMap hm = new HashMap();
                    jpql = "select i from PatientReportItemValue i where i.patientReport=:ptRp and i.investigationItem=:inv ";
                    hm.put("ptRp", ptReport);
                    hm.put("inv", ii);

                    val = getPtRivFacade().findFirstByJpql(jpql, hm);

                    if (val == null) {
                        val = new PatientReportItemValue();
                        
                        if (ii.getIxItemValueType() == InvestigationItemValueType.Varchar) {
                            val.setStrValue(getDefaultVarcharValue((InvestigationItem) ii, currentReportPatient));
                        } else if (ii.getIxItemValueType() == InvestigationItemValueType.Memo) {
                            val.setLobValue(getDefaultMemoValue((InvestigationItem) ii, currentReportPatient));
                        } else if (ii.getIxItemValueType() == InvestigationItemValueType.Double) {
                            val.setDoubleValue(getDefaultDoubleValue((InvestigationItem) ii, currentReportPatient));
                        } else if (ii.getIxItemValueType() == InvestigationItemValueType.Image) {
                            val.setBaImage(getDefaultImageValue((InvestigationItem) ii, currentReportPatient));
                        }
                        
                        val.setInvestigationItem((InvestigationItem) ii);
                        val.setPatient(currentReportPatient);
                        val.setPatientEncounter(ptReport.getPatientInvestigation().getEncounter());
                        val.setPatientReport(ptReport);
                    }
                }
            } else if (ii.getIxItemType() == InvestigationItemType.WarningFlag && !ii.isRetired()) {
                val = new PatientReportItemValue();
                
                val.setStrValue(ii.getHtmltext());
                val.setInvestigationItem((InvestigationItem) ii);
                val.setPatient(currentReportPatient);
                val.setPatientEncounter(ptReport.getPatientInvestigation().getEncounter());
                val.setPatientReport(ptReport);
                
            } else if (ii.getIxItemType() == InvestigationItemType.DynamicLabel && !ii.isRetired()) {
                if (ptReport.getId() == null || ptReport.getId() == 0) {
                    val = new PatientReportItemValue();
                    
                    val.setStrValue(getPatientDynamicLabel((InvestigationItem) ii, currentReportPatient));
                    val.setInvestigationItem((InvestigationItem) ii);
                    val.setPatient(currentReportPatient);
                    val.setPatientEncounter(ptReport.getPatientInvestigation().getEncounter());
                    val.setPatientReport(ptReport);
                    
                } else {
                    jpql = "select i from PatientReportItemValue i where i.patientReport.id = " + ptReport.getId() + " and i.investigationItem.id = " + ii.getId() + " and i.investigationItem.ixItemType = com.divudi.core.data.InvestigationItemType.DynamicLabel";

                    val = getPtRivFacade().findFirstByJpql(jpql);

                    if (val == null) {
                        val = new PatientReportItemValue();
                        
                        val.setStrValue(getPatientDynamicLabel((InvestigationItem) ii, currentReportPatient));
                        val.setInvestigationItem((InvestigationItem) ii);
                        val.setPatient(currentReportPatient);
                        val.setPatientEncounter(ptReport.getPatientInvestigation().getEncounter());
                        val.setPatientReport(ptReport);
                    }
                }
            }

            if (val != null) {
                if(val.getId() == null){
                    val.setAllowToExportChart(ii.isAllowToExportChart());
                    getPtRivFacade().create(val);
                    ptReport.getPatientReportItemValues().add(val);
                }
            }
        }
        // Use the same order the report shows when it is reopened later.
        ptReport.sortValues();
    }

    public void addPatientReportItemValuesForTemplateReport(PatientReport ptReport) {
         System.out.println("addPatientReportItemValuesForTemplateReport");
        String sql = "";
        Investigation temIx = (Investigation) ptReport.getItem();
        for (ReportItem ii : new ArrayList<>(temIx.getReportItems())) {
            System.out.println("ii = " + ii);
            System.out.println("ii.getName = " + ii.getName());
            PatientReportItemValue val = null;
            if ((ii.getIxItemType() == InvestigationItemType.Value
                    || ii.getIxItemType() == InvestigationItemType.Image
                    || ii.getIxItemType() == InvestigationItemType.ExternalImage
                    || ii.getIxItemType() == InvestigationItemType.ReportImage
                    || ii.getIxItemType() == InvestigationItemType.Calculation
                    || ii.getIxItemType() == InvestigationItemType.Flag
                    || ii.getIxItemType() == InvestigationItemType.Html
                    || ii.getIxItemType() == InvestigationItemType.Template)
                    && !ii.isRetired()) {
                if (ptReport.getId() == null || ptReport.getId() == 0) {

                    val = new PatientReportItemValue();
                    if (ii.getIxItemType() == InvestigationItemType.Html) {
                        // Html items always store their content as lobValue regardless of ixItemValueType
                        val.setLobValue(getDefaultMemoValue((InvestigationItem) ii, ptReport.getPatientInvestigation().getPatient()));
                    } else if (ii.getIxItemValueType() == InvestigationItemValueType.Varchar) {
                        val.setStrValue(getDefaultVarcharValue((InvestigationItem) ii, ptReport.getPatientInvestigation().getPatient()));
                    } else if (ii.getIxItemValueType() == InvestigationItemValueType.Memo) {
                        val.setLobValue(getDefaultMemoValue((InvestigationItem) ii, ptReport.getPatientInvestigation().getPatient()));
                    } else if (ii.getIxItemValueType() == InvestigationItemValueType.Double) {
                        val.setDoubleValue(getDefaultDoubleValue((InvestigationItem) ii, ptReport.getPatientInvestigation().getPatient()));
                    } else if (ii.getIxItemValueType() == InvestigationItemValueType.Image) {
                        val.setBaImage(getDefaultImageValue((InvestigationItem) ii, ptReport.getPatientInvestigation().getPatient()));
                    }
                    val.setInvestigationItem((InvestigationItem) ii);
                    val.setPatient(ptReport.getPatientInvestigation().getPatient());
                    val.setPatientEncounter(ptReport.getPatientInvestigation().getEncounter());
                    val.setPatientReport(ptReport);

                } else {
                    sql = "select i from PatientReportItemValue i where i.patientReport=:ptRp"
                            + " and i.investigationItem=:inv ";
                    HashMap hm = new HashMap();
                    hm.put("ptRp", ptReport);
                    hm.put("inv", ii);
                    val = getPtRivFacade().findFirstByJpql(sql, hm);
                    if (val == null) {
                        val = new PatientReportItemValue();
                        if (ii.getIxItemType() == InvestigationItemType.Html) {
                            // Html items always store their content as lobValue regardless of ixItemValueType
                            val.setLobValue(getDefaultMemoValue((InvestigationItem) ii, ptReport.getPatientInvestigation().getPatient()));
                        } else if (ii.getIxItemValueType() == InvestigationItemValueType.Varchar) {
                            val.setStrValue(getDefaultVarcharValue((InvestigationItem) ii, ptReport.getPatientInvestigation().getPatient()));
                        } else if (ii.getIxItemValueType() == InvestigationItemValueType.Memo) {
                            val.setLobValue(getDefaultMemoValue((InvestigationItem) ii, ptReport.getPatientInvestigation().getPatient()));
                        } else if (ii.getIxItemValueType() == InvestigationItemValueType.Double) {
                            val.setDoubleValue(getDefaultDoubleValue((InvestigationItem) ii, ptReport.getPatientInvestigation().getPatient()));
                        } else if (ii.getIxItemValueType() == InvestigationItemValueType.Image) {
                            val.setBaImage(getDefaultImageValue((InvestigationItem) ii, ptReport.getPatientInvestigation().getPatient()));
                        }
                        val.setInvestigationItem((InvestigationItem) ii);
                        val.setPatient(ptReport.getPatientInvestigation().getPatient());
                        val.setPatientEncounter(ptReport.getPatientInvestigation().getEncounter());
                        val.setPatientReport(ptReport);
                    }

                }
            } else if (ii.getIxItemType() == InvestigationItemType.DynamicLabel && !ii.isRetired()) {
                if (ptReport.getId() == null || ptReport.getId() == 0) {

                    val = new PatientReportItemValue();
                    val.setStrValue(getPatientDynamicLabel((InvestigationItem) ii, ptReport.getPatientInvestigation().getPatient()));
                    val.setInvestigationItem((InvestigationItem) ii);
                    val.setPatient(ptReport.getPatientInvestigation().getPatient());
                    val.setPatientEncounter(ptReport.getPatientInvestigation().getEncounter());
                    val.setPatientReport(ptReport);
                    // ptReport.getPatientReportItemValues().add(val);
                    ////// // System.out.println("New value added to pr teport" + ptReport);

                } else {
                    sql = "select i from PatientReportItemValue i where i.patientReport.id = " + ptReport.getId() + " and i.investigationItem.id = " + ii.getId() + " and i.investigationItem.ixItemType = com.divudi.core.data.InvestigationItemType.Value";
                    val = getPtRivFacade().findFirstByJpql(sql);
                    if (val == null) {
                        val = new PatientReportItemValue();
                        val.setStrValue(getPatientDynamicLabel((InvestigationItem) ii, ptReport.getPatientInvestigation().getPatient()));
                        val.setInvestigationItem((InvestigationItem) ii);
                        val.setPatient(ptReport.getPatientInvestigation().getPatient());
                        val.setPatientEncounter(ptReport.getPatientInvestigation().getEncounter());
                        val.setPatientReport(ptReport);
                        // ptReport.getPatientReportItemValues().add(val);
                        ////// // System.out.println("value added to pr teport" + ptReport);

                    }

                }
            }

            if (val != null) {

                getPtRivFacade().create(val);

                ptReport.getPatientReportItemValues().add(val);
            }
        }
        // Use the same order the report shows when it is reopened later.
        ptReport.sortValues();
    }

    public void addMicrobiologyReportItemValuesForReport(PatientReport ptReport) {
        String sql = "";
//        ////// // System.out.println("going to add microbiology report item values for report");
        Investigation temIx = (Investigation) ptReport.getItem();
//        ////// // System.out.println("Items getting for ix is - " + temIx.getName());
        for (ReportItem ii : new ArrayList<>(temIx.getReportItems())) {
//            ////// // System.out.println("report items is " + ii.getName());
            if (ii.isRetired()) {
//                ////// // System.out.println("retired = " + ii.isRetired());
                continue;
            }
            PatientReportItemValue val = null;
            if ((ii.getIxItemType() == InvestigationItemType.Value || ii.getIxItemType() == InvestigationItemType.DynamicLabel)) {
                if (ii.getIxItemValueType() == InvestigationItemValueType.Memo) {
//                    System.err.println("1");
                    sql = "select i from PatientReportItemValue i where i.patientReport=:ptRp"
                            + " and i.investigationItem=:inv ";
                    HashMap hm = new HashMap();
//                    ReportItem r = new ReportItem();
//                    r.isRetired()
                    hm.put("ptRp", ptReport);
                    hm.put("inv", ii);
                    val = getPtRivFacade().findFirstByJpql(sql, hm);
//                    ////// // System.out.println("val is " + val);
                    if (val == null) {
                        val = new PatientReportItemValue();
                        val.setLobValue(getDefaultMemoValue((InvestigationItem) ii, ptReport.getPatientInvestigation().getPatient()));
                        val.setInvestigationItem((InvestigationItem) ii);
                        val.setPatient(ptReport.getPatientInvestigation().getPatient());
                        val.setPatientEncounter(ptReport.getPatientInvestigation().getEncounter());
                        val.setPatientReport(ptReport);

                        //added by safrin
                        getPtRivFacade().create(val);
                        ptReport.getPatientReportItemValues().add(val);

//                        ////// // System.out.println("value added to pr teport" + ptReport);
                    }

                }
            }

        }

        //Add Antibiotics
        List<Antibiotic> abs = getAntibioticFacade().findByJpql("select a from Antibiotic a where a.retired=false order by a.name");

        for (Antibiotic a : abs) {
            InvestigationItem ii = investigationItemForAntibiotic(a, ptReport.getPatientInvestigation().getInvestigation());
            PatientReportItemValue val;
            sql = "select i from PatientReportItemValue i where i.patientReport=:ptRp"
                    + " and i.investigationItem=:inv";
            HashMap hm = new HashMap();
            hm.put("ptRp", ptReport);
            hm.put("inv", ii);

            val = getPtRivFacade().findFirstByJpql(sql, hm);
            if (val == null) {
                val = new PatientReportItemValue();
                val.setStrValue("");
                val.setInvestigationItem(ii);
                val.setPatient(ptReport.getPatientInvestigation().getPatient());
                val.setPatientEncounter(ptReport.getPatientInvestigation().getEncounter());
                val.setPatientReport(ptReport);

                //Added by Safrin
                getPtRivFacade().create(val);
                ptReport.getPatientReportItemValues().add(val);
            }

        }
        //System.err.println("items :" + ptReport.getPatientReportItemValues());
        // Use the same order the report shows when it is reopened later.
        ptReport.sortValues();
    }

    /**
     * Adds only the non-antibiotic report item values (Value / DynamicLabel of
     * Memo type) and placeholder rows for ExternalImage items for a
     * microbiology report. The antibiotic sensitivity list is NOT created
     * here - antibiotic groups are added manually afterwards using
     * {@link #addAntibioticGroupWithValues(PatientReport, String, WebUser)}.
     */
    public void addMicrobiologyNonAntibioticReportItemValuesForReport(PatientReport ptReport) {
        String sql;
        Investigation temIx = (Investigation) ptReport.getItem();
        for (ReportItem ii : new ArrayList<>(temIx.getReportItems())) {
            if (ii.isRetired()) {
                continue;
            }
            PatientReportItemValue val = null;
            if ((ii.getIxItemType() == InvestigationItemType.Value || ii.getIxItemType() == InvestigationItemType.DynamicLabel)) {
                if (ii.getIxItemValueType() == InvestigationItemValueType.Memo) {
                    sql = "select i from PatientReportItemValue i where i.patientReport=:ptRp"
                            + " and i.investigationItem=:inv ";
                    HashMap hm = new HashMap();
                    hm.put("ptRp", ptReport);
                    hm.put("inv", ii);
                    val = getPtRivFacade().findFirstByJpql(sql, hm);
                    if (val == null) {
                        val = new PatientReportItemValue();
                        val.setLobValue(getDefaultMemoValue((InvestigationItem) ii, ptReport.getPatientInvestigation().getPatient()));
                        val.setInvestigationItem((InvestigationItem) ii);
                        val.setPatient(ptReport.getPatientInvestigation().getPatient());
                        val.setPatientEncounter(ptReport.getPatientInvestigation().getEncounter());
                        val.setPatientReport(ptReport);
                        getPtRivFacade().create(val);
                        ptReport.getPatientReportItemValues().add(val);
                    }
                }
            } else if (ii.getIxItemType() == InvestigationItemType.ExternalImage) {
                sql = "select i from PatientReportItemValue i where i.patientReport=:ptRp"
                        + " and i.investigationItem=:inv ";
                HashMap hm = new HashMap();
                hm.put("ptRp", ptReport);
                hm.put("inv", ii);
                val = getPtRivFacade().findFirstByJpql(sql, hm);
                if (val == null) {
                    val = new PatientReportItemValue();
                    val.setInvestigationItem((InvestigationItem) ii);
                    val.setPatient(ptReport.getPatientInvestigation().getPatient());
                    val.setPatientEncounter(ptReport.getPatientInvestigation().getEncounter());
                    val.setPatientReport(ptReport);
                    getPtRivFacade().create(val);
                    ptReport.getPatientReportItemValues().add(val);
                }
            }
        }
        // Use the same order the report shows when it is reopened later.
        ptReport.sortValues();
    }

    /**
     * Creates a new antibiotic group for the report and populates it with a
     * fresh antibiotic sensitivity list (one row per active antibiotic).
     *
     * The group is persisted and flushed first so its generated id is assigned
     * to the same instance; the antibiotic values are then created referencing
     * that managed group. This avoids the detached-merge pitfall where the
     * group id stays null (which previously caused the values to fail to
     * persist and the group to be duplicated on the next merge).
     *
     * The new group and values are also added to the report's in-memory
     * collections so the UI reflects them immediately after an AJAX update.
     */
    public PatientReportGroup addAntibioticGroupWithValues(PatientReport ptReport, String groupName, WebUser creator) {
        PatientReportGroup group = new PatientReportGroup();
        group.setGroupName(groupName);
        group.setPatientReport(ptReport);
        group.setCreatedAt(new Date());
        group.setCreater(creator);
        patientReportGroupFacade.createAndFlush(group);

        if (ptReport.getPatientReportGroups() == null) {
            ptReport.setPatientReportGroups(new ArrayList<>());
        }
        ptReport.getPatientReportGroups().add(group);

        List<Antibiotic> abs = getAntibioticFacade().findByJpql("select a from Antibiotic a where a.retired=false order by a.name");
        for (Antibiotic a : abs) {
            InvestigationItem ii = investigationItemForAntibiotic(a, ptReport.getPatientInvestigation().getInvestigation());
            PatientReportItemValue val = new PatientReportItemValue();
            val.setStrValue("");
            val.setInvestigationItem(ii);
            val.setPatient(ptReport.getPatientInvestigation().getPatient());
            val.setPatientEncounter(ptReport.getPatientInvestigation().getEncounter());
            val.setPatientReport(ptReport);
            val.setPatientReportGroup(group);
            getPtRivFacade().create(val);
            ptReport.getPatientReportItemValues().add(val);
        }

        addOrganismCommentValue(ptReport, group);
        return group;
    }

    /**
     * Permanently deletes one organism (antibiotic group) from a Microbiology
     * report, together with all its values (antibiotic results and comment).
     * The rows are first taken out of the report's lists so a later save of
     * the report does not write them back. Values go before the group because
     * each value references its group.
     */
    public void removeOrganismGroup(PatientReport ptReport, PatientReportGroup group) {
        if (ptReport == null || group == null) {
            return;
        }
        Long groupId = group.getId();

        List<PatientReportItemValue> valuesToRemove = new ArrayList<>();
        if (ptReport.getPatientReportItemValues() != null) {
            java.util.Iterator<PatientReportItemValue> it = ptReport.getPatientReportItemValues().iterator();
            while (it.hasNext()) {
                PatientReportItemValue v = it.next();
                PatientReportGroup g = v.getPatientReportGroup();
                if (g != null && (g == group || (groupId != null && groupId.equals(g.getId())))) {
                    valuesToRemove.add(v);
                    it.remove();
                }
            }
        }

        PatientReportGroup groupToRemove = group;
        if (ptReport.getPatientReportGroups() != null) {
            java.util.Iterator<PatientReportGroup> git = ptReport.getPatientReportGroups().iterator();
            while (git.hasNext()) {
                PatientReportGroup g = git.next();
                if (g == group || (groupId != null && groupId.equals(g.getId()))) {
                    groupToRemove = g;
                    git.remove();
                }
            }
        }

        for (PatientReportItemValue v : valuesToRemove) {
            if (v.getId() != null) {
                getPtRivFacade().remove(v);
            }
        }
        if (groupToRemove.getId() != null) {
            patientReportGroupFacade.remove(groupToRemove);
        }
    }

    /**
     * Renames one organism (antibiotic group) of a Microbiology report. The
     * page and the printed report match values to their organism by group
     * name, so every in-memory copy of the group (in the report's group list
     * and on each value) gets the new name before the group is saved.
     */
    public void renameOrganismGroup(PatientReport ptReport, PatientReportGroup group, String newName) {
        if (ptReport == null || group == null || newName == null) {
            return;
        }
        Long groupId = group.getId();
        group.setGroupName(newName);

        if (ptReport.getPatientReportGroups() != null) {
            for (PatientReportGroup g : ptReport.getPatientReportGroups()) {
                if (g == group || (groupId != null && groupId.equals(g.getId()))) {
                    g.setGroupName(newName);
                }
            }
        }
        if (ptReport.getPatientReportItemValues() != null) {
            for (PatientReportItemValue v : ptReport.getPatientReportItemValues()) {
                PatientReportGroup g = v.getPatientReportGroup();
                if (g != null && (g == group || (groupId != null && groupId.equals(g.getId())))) {
                    g.setGroupName(newName);
                }
            }
        }

        if (groupId != null) {
            patientReportGroupFacade.edit(group);
        }
    }

    /**
     * Creates the empty comment value for a newly added organism (antibiotic
     * group), so the user can type a comment inside that organism's section.
     */
    private void addOrganismCommentValue(PatientReport ptReport, PatientReportGroup group) {
        Investigation ix = ptReport.getPatientInvestigation().getInvestigation();
        InvestigationItem commentItem = investigationItemForOrganismComment(ix);
        if (commentItem == null) {
            return;
        }
        PatientReportItemValue val = new PatientReportItemValue();
        val.setLobValue("");
        val.setInvestigationItem(commentItem);
        val.setPatient(ptReport.getPatientInvestigation().getPatient());
        val.setPatientEncounter(ptReport.getPatientInvestigation().getEncounter());
        val.setPatientReport(ptReport);
        val.setPatientReportGroup(group);
        getPtRivFacade().create(val);
        ptReport.getPatientReportItemValues().add(val);
    }

    /**
     * Returns the item that holds an organism comment on a report. Uses the
     * investigation's own item when its format has one, otherwise a shared
     * item. The investigation is never changed.
     */
    public InvestigationItem investigationItemForOrganismComment(Investigation i) {
        if (i == null) {
            return null;
        }
        return findOrCreateReportOnlyItem(i, "Comment", InvestigationItemType.OrganismComment,
                InvestigationItemValueType.Memo, null);
    }

    @EJB
    AntibioticFacade antibioticFacade;
    @EJB
    InvestigationItemFacade iiFacade;

    /**
     * Returns the item that holds the result of an antibiotic on a report. Uses
     * the investigation's own item when its format has one, otherwise a shared
     * item. The investigation is never changed (#25331).
     *
     * @param a the antibiotic to find or create an item for
     * @param i the investigation of the report
     * @return the existing or newly created item
     */
    public InvestigationItem investigationItemForAntibiotic(Antibiotic a, Investigation i) {
        return findOrCreateReportOnlyItem(i, a.getName(), InvestigationItemType.Antibiotic,
                InvestigationItemValueType.Varchar, "90%");
    }

    /**
     * Finds an item in the investigation's format, then a shared item, and
     * creates the shared item on first use.
     *
     * A shared item has no investigation. Do not set one on a new item here:
     * ReportItem.item cascades persist, so create() can then insert a copy of
     * the investigation.
     */
    private InvestigationItem findOrCreateReportOnlyItem(Investigation i, String name,
            InvestigationItemType type, InvestigationItemValueType valueType, String cssTop) {
        boolean matchName = type == InvestigationItemType.Antibiotic;
        String conditions = " and ii.retired=false "
                + " and ii.ixItemType=:iit "
                + (matchName ? " and ii.name=:n " : "")
                + " order by ii.id";
        Map<String, Object> m = new HashMap<>();
        m.put("iit", type);
        if (matchName) {
            m.put("n", name);
        }

        if (i != null) {
            Map<String, Object> ownItem = new HashMap<>(m);
            ownItem.put("i", i);
            InvestigationItem own = getIiFacade().findFirstByJpql(
                    "select ii from InvestigationItem ii where ii.item=:i " + conditions, ownItem);
            if (own != null) {
                return own;
            }
        }
        InvestigationItem ii = getIiFacade().findFirstByJpql(
                "select ii from InvestigationItem ii where ii.item is null " + conditions, m);
        if (ii == null) {
            ii = new InvestigationItem();
            ii.setName(name);
            ii.setIxItemType(type);
            ii.setIxItemValueType(valueType);
            ii.setCssTop(cssTop);
            getIiFacade().create(ii);
        }
        return ii;
    }

    @EJB
    InvestigationFacade ixFacade;

    public InvestigationFacade getIxFacade() {
        return ixFacade;
    }

    public void setIxFacade(InvestigationFacade ixFacade) {
        this.ixFacade = ixFacade;
    }

    public AntibioticFacade getAntibioticFacade() {
        return antibioticFacade;
    }

    public void setAntibioticFacade(AntibioticFacade antibioticFacade) {
        this.antibioticFacade = antibioticFacade;
    }

    @EJB
    InvestigationItemValueFlagFacade iivfFacade;

    public InvestigationItemValueFlagFacade getIivfFacade() {
        return iivfFacade;
    }

    public void setIivfFacade(InvestigationItemValueFlagFacade iivfFacade) {
        this.iivfFacade = iivfFacade;
    }

    public String getPatientDynamicLabel(InvestigationItem ii, Patient p) {
        String dl;
        String sql;
        dl = ii.getName();
        long ageInDays = CommonFunctions.calculateAgeInDays(p.getPerson().getDob(), Calendar.getInstance().getTime());
        sql = "select f from InvestigationItemValueFlag f where f.retired=false and f.fromAge <= " + ageInDays + " and f.toAge >= " + ageInDays + " and f.investigationItemOfLabelType.id = " + ii.getId();
        List<InvestigationItemValueFlag> fs = iivfFacade.findByJpql(sql);
        for (InvestigationItemValueFlag f : fs) {
            if (f.getSex() == p.getPerson().getSex()) {
                dl = f.getFlagMessage();
            }
        }
        return dl;
    }

    public InvestigationItemFacade getIxItemFacade() {
        return ixItemFacade;
    }

    public void setIxItemFacade(InvestigationItemFacade ixItemFacade) {
        this.ixItemFacade = ixItemFacade;
    }

    public PatientReportItemValueFacade getPtRivFacade() {
        return ptRivFacade;
    }

    public void setPtRivFacade(PatientReportItemValueFacade ptRivFacade) {
        this.ptRivFacade = ptRivFacade;
    }

    public PatientReportFacade getPrFacade() {
        return prFacade;
    }

    public void setPrFacade(PatientReportFacade prFacade) {
        this.prFacade = prFacade;
    }

    public InvestigationItemFacade getIiFacade() {
        return iiFacade;
    }

    public void setIiFacade(InvestigationItemFacade iiFacade) {
        this.iiFacade = iiFacade;
    }

}
