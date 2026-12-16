package com.divudi.bean.common;

import com.divudi.core.data.InstitutionType;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class InstitutionControllerUserInstitutionTypesTest {

    @Test
    public void userInstitutionTypesKeepCompanyAndAddAgencyTypes() {
        List<InstitutionType> types = Arrays.asList(InstitutionController.USER_INSTITUTION_TYPES);
        assertTrue(types.contains(InstitutionType.Company));
        assertTrue(types.contains(InstitutionType.Agency));
        assertTrue(types.contains(InstitutionType.OnlineBookingAgent));
        assertEquals(3, types.size());
    }
}
