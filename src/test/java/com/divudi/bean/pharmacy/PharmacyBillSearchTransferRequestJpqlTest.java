package com.divudi.bean.pharmacy;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies that the transfer request search JPQL gives no literal value to the
 * DTO constructor, which EclipseLink cannot prepare (#27511).
 */
class PharmacyBillSearchTransferRequestJpqlTest {

    private static final String CONSTRUCTOR = "PharmacyTransferRequestListDTO(";

    @Test
    void constructorArgumentsHaveNoLiteralValue() {
        List<String> arguments = constructorArguments(PharmacyBillSearch.buildTransferRequestSearchJpql());
        assertEquals(8, arguments.size());
        for (String argument : arguments) {
            assertFalse(argument.equalsIgnoreCase("NULL"), "literal NULL argument");
            assertFalse(argument.equals("''"), "literal empty string argument");
        }
        assertEquals("canBill.createdAt", arguments.get(6));
        assertEquals("COALESCE(canCreatorPerson.name, '')", arguments.get(7));
    }

    @Test
    void cancellationValuesComeFromLeftJoinsOfTheCancelBill() {
        String jpql = PharmacyBillSearch.buildTransferRequestSearchJpql();
        assertTrue(jpql.contains("LEFT JOIN b.cancelledBill canBill "));
        assertTrue(jpql.contains("LEFT JOIN canBill.creater canCreator "));
        assertTrue(jpql.contains("LEFT JOIN canCreator.webUserPerson canCreatorPerson "));
    }

    @Test
    void textThatTheSearchCriteriaRewriteIsKept() {
        String jpql = PharmacyBillSearch.buildTransferRequestSearchJpql();
        assertTrue(jpql.contains("FROM Bill b "));
        assertTrue(jpql.contains("b.billType = :bt"));
        assertTrue(jpql.contains("WHERE "));
    }

    /**
     * Splits the constructor call at its top level commas.
     */
    private static List<String> constructorArguments(String jpql) {
        List<String> arguments = new ArrayList<>();
        int depth = 0;
        int start = jpql.indexOf(CONSTRUCTOR) + CONSTRUCTOR.length();
        for (int i = start; i < jpql.length(); i++) {
            char c = jpql.charAt(i);
            if (c == '(') {
                depth++;
            } else if (c == ')' && depth > 0) {
                depth--;
            } else if (depth == 0 && (c == ',' || c == ')')) {
                arguments.add(jpql.substring(start, i).trim());
                start = i + 1;
                if (c == ')') {
                    break;
                }
            }
        }
        return arguments;
    }
}
