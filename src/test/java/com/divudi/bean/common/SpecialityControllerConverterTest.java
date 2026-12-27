package com.divudi.bean.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import javax.faces.application.FacesMessage;
import javax.faces.convert.ConverterException;
import org.junit.jupiter.api.Test;

/**
 * A speciality typed in an autocomplete but not picked from the list reaches the
 * converter as text. It must give a conversion message, not the System Error page.
 */
class SpecialityControllerConverterTest {

    private final SpecialityController.SpecialityControllerConverter converter = new SpecialityController.SpecialityControllerConverter();

    @Test
    void typedTextGivesConversionMessage() {
        ConverterException ex = assertThrows(ConverterException.class,
                () -> converter.getAsObject(null, null, "Card"));
        assertEquals(FacesMessage.SEVERITY_ERROR, ex.getFacesMessage().getSeverity());
        assertEquals("Please select a speciality from the list.", ex.getFacesMessage().getSummary());
    }

    @Test
    void emptyValueGivesNull() {
        assertNull(converter.getAsObject(null, null, ""));
        assertNull(converter.getAsObject(null, null, null));
    }
}
