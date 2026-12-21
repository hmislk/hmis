/*
 * Open Hospital Management Information System
 * Dr M H B Ariyaratne
 * buddhika.ari@gmail.com
 */
package com.divudi.ws.common;

import java.util.Set;
import javax.ws.rs.core.Application;

/**
 *
 * @author Archmage-Dushan - Modified 
 */
@javax.ws.rs.ApplicationPath("api")
public class ApplicationConfig extends Application {

    @Override
    public Set<Class<?>> getClasses() {
        Set<Class<?>> resources = new java.util.HashSet<>();
        // Use Jackson 2.x JAXB-aware provider and fail fast if not found
        try {
            Class<?> jacksonProvider = Class.forName("com.fasterxml.jackson.jaxrs.json.JacksonJaxbJsonProvider");
            resources.add(jacksonProvider);
        } catch (ClassNotFoundException ex) {
            throw new RuntimeException("Jackson JSON provider not found", ex);
        }
        addRestResourceClasses(resources);
        return resources;
    }

    /**
     * Do not modify addRestResourceClasses() method.
     * It is automatically populated with
     * all resources defined in the project.
     * If required, comment out calling this method in getClasses().
     */
    private void addRestResourceClasses(Set<Class<?>> resources) {
        resources.add(com.divudi.ws.channel.ChannelApi.class);
        resources.add(com.divudi.ws.channel.ChannelSpecialityApi.class);
        resources.add(com.divudi.ws.channel.CorsResponseFilter.class);
        resources.add(com.divudi.ws.clinical.ClinicalMetadataApi.class);
        resources.add(com.divudi.ws.clinical.FavouriteMedicineApi.class);
        resources.add(com.divudi.ws.common.ApiMembership.class);
        resources.add(com.divudi.ws.common.CapabilityStatementResource.class);
        resources.add(com.divudi.ws.common.CategoryApi.class);
        resources.add(com.divudi.ws.common.ConfigResource.class);
        resources.add(com.divudi.ws.common.LoginHistoryApi.class);
        resources.add(com.divudi.ws.common.MaintenanceWindowApi.class);
        resources.add(com.divudi.ws.common.PaymentSchemeApi.class);
        resources.add(com.divudi.ws.common.StaffApi.class);
        resources.add(com.divudi.ws.common.SubscriptionApi.class);
        resources.add(com.divudi.ws.common.UserManagementApi.class);
        resources.add(com.divudi.ws.common.UserRoleApi.class);
        resources.add(com.divudi.ws.fhir.Fhir.class);
        resources.add(com.divudi.ws.fhir.PatientFhirApi.class);
        resources.add(com.divudi.ws.finance.BalanceHistoryApi.class);
        resources.add(com.divudi.ws.finance.BillDataCorrectionApi.class);
        resources.add(com.divudi.ws.finance.CostingData.class);
        resources.add(com.divudi.ws.finance.DrawerApi.class);
        resources.add(com.divudi.ws.finance.Finance.class);
        resources.add(com.divudi.ws.finance.Qb.class);
        resources.add(com.divudi.ws.forms.FormApi.class);
        resources.add(com.divudi.ws.institution.DepartmentApi.class);
        resources.add(com.divudi.ws.institution.InstitutionApi.class);
        resources.add(com.divudi.ws.institution.SiteApi.class);
        resources.add(com.divudi.ws.investigation.InvestigationApi.class);
        resources.add(com.divudi.ws.investigation.InvestigationComponentApi.class);
        resources.add(com.divudi.ws.investigation.InvestigationFeeApi.class);
        resources.add(com.divudi.ws.investigation.InvestigationFormatApi.class);
        resources.add(com.divudi.ws.investigation.InvestigationFullApi.class);
        resources.add(com.divudi.ws.investigation.InvestigationValidatorApi.class);
        resources.add(com.divudi.ws.investigation.ReportFormatApi.class);
        resources.add(com.divudi.ws.inward.AdmissionChargeApi.class);
        resources.add(com.divudi.ws.inward.AdmissionNumberApi.class);
        resources.add(com.divudi.ws.inward.AdmissionSearchApi.class);
        resources.add(com.divudi.ws.inward.ApiInward.class);
        resources.add(com.divudi.ws.inward.InpatientPackageApi.class);
        resources.add(com.divudi.ws.inward.InwardDiscountMatrixApi.class);
        resources.add(com.divudi.ws.inward.InwardDocumentTemplateApi.class);
        resources.add(com.divudi.ws.inward.InwardPriceAdjustmentApi.class);
        resources.add(com.divudi.ws.inward.InwardRoomApi.class);
        resources.add(com.divudi.ws.inward.InwardRoomCategoryApi.class);
        resources.add(com.divudi.ws.inward.InwardRoomFacilityChargeApi.class);
        resources.add(com.divudi.ws.inward.ItemRequestApi.class);
        resources.add(com.divudi.ws.inward.PriceMatrixInwardApi.class);
        resources.add(com.divudi.ws.inward.TimedItemApi.class);
        resources.add(com.divudi.ws.membership.LoyaltyRateApi.class);
        resources.add(com.divudi.ws.lims.AnalyzerTestApi.class);
        resources.add(com.divudi.ws.lims.Lims.class);
        resources.add(com.divudi.ws.lims.LimsMiddlewareController.class);
        resources.add(com.divudi.ws.lims.MachineApi.class);
        resources.add(com.divudi.ws.lims.MiddlewareController.class);
        resources.add(com.divudi.ws.lims.PatientSampleApi.class);
        resources.add(com.divudi.ws.pharmacy.PharmaceuticalConfigApi.class);
        resources.add(com.divudi.ws.pharmacy.PharmaceuticalItemApi.class);
        resources.add(com.divudi.ws.pharmacy.PharmacyAdjustmentApi.class);
        resources.add(com.divudi.ws.pharmacy.PharmacyBatchApi.class);
        resources.add(com.divudi.ws.pharmacy.PharmacyBfdBackfillApi.class);
        resources.add(com.divudi.ws.pharmacy.PharmacyDiscountApi.class);
        resources.add(com.divudi.ws.pharmacy.PharmacyF15ReportApi.class);
        resources.add(com.divudi.ws.pharmacy.PharmacyGrnBifdBackfillApi.class);
        resources.add(com.divudi.ws.pharmacy.PharmacyItemApi.class);
        resources.add(com.divudi.ws.pharmacy.PharmacyItemSupplierApi.class);
        resources.add(com.divudi.ws.pharmacy.PharmacyPurchaseOrdersApi.class);
        resources.add(com.divudi.ws.pharmacy.PharmacySearchApi.class);
        resources.add(com.divudi.ws.pharmacy.PharmacyTransferBifdBackfillApi.class);
        resources.add(com.divudi.ws.pharmacy.PharmacyTransferDeptTypeBackfillApi.class);
        resources.add(com.divudi.ws.pharmacy.StockHistoryApi.class);
        resources.add(com.divudi.ws.pharmacy.WarmupApi.class);
        resources.add(com.divudi.ws.pricing.CollectingCentreFeesApi.class);
        resources.add(com.divudi.ws.sap.SapBillingApi.class);
        resources.add(com.divudi.ws.sap.SapInventoryApi.class);
        resources.add(com.divudi.ws.service.ItemMappingApi.class);
        resources.add(com.divudi.ws.service.ServiceApi.class);
    }
    
}
