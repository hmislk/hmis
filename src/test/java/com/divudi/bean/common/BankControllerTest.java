package com.divudi.bean.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.divudi.core.data.InstitutionType;
import com.divudi.core.entity.Institution;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Issue #27514: a selection list bound to a bank must keep a value which the
 * bank list does not have.
 */
class BankControllerTest {

    private final Institution first = institution(1L, InstitutionType.Bank);
    private final Institution second = institution(2L, InstitutionType.Bank);
    private final List<Institution> banks = new ArrayList<>(Arrays.asList(first, second));
    private final BankController controller = new BankController();

    @BeforeEach
    void loadBanks() throws ReflectiveOperationException {
        Field items = BankController.class.getDeclaredField("items");
        items.setAccessible(true);
        items.set(controller, banks);
    }

    @Test
    void noSelectionAddsNothing() {
        assertEquals(Arrays.asList(first, second), controller.itemsIncluding(null));
    }

    @Test
    void listedBankShowsOnce() {
        assertEquals(Arrays.asList(first, second), controller.itemsIncluding(second));
    }

    @Test
    void unlistedValueIsAChoiceAndTheBankListStaysAsItWas() {
        Institution branch = institution(3L, InstitutionType.branch);

        List<Institution> choices = controller.itemsIncluding(branch);

        assertEquals(3, choices.size());
        assertSame(branch, choices.get(0));
        assertEquals(Arrays.asList(first, second), controller.getItems());
    }

    private static Institution institution(long id, InstitutionType type) {
        Institution institution = new Institution();
        institution.setId(id);
        institution.setInstitutionType(type);
        return institution;
    }
}
