package com.divudi.bean.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import javax.faces.application.FacesMessage;
import javax.faces.convert.ConverterException;
import org.junit.jupiter.api.Test;

/**
 * A doctor name typed in an autocomplete but not picked from the list reaches the
 * converter as text. It must give a conversion message, not an unchecked exception
 * that shows the System Error page (#26562).
 */
class DoctorControllerConverterTest {

    private final DoctorController.DoctorControllerConverter converter = new DoctorController.DoctorControllerConverter();

    @Test
    void typedTextGivesConversionMessage() {
        ConverterException ex = assertThrows(ConverterException.class,
                () -> converter.getAsObject(null, null, "Dr"));
        assertEquals(FacesMessage.SEVERITY_ERROR, ex.getFacesMessage().getSeverity());
        assertEquals(DoctorController.DoctorControllerConverter.NOT_SELECTED_MESSAGE, ex.getFacesMessage().getSummary());
    }

    @Test
    void emptyValueGivesNull() {
        assertNull(converter.getAsObject(null, null, ""));
        assertNull(converter.getAsObject(null, null, null));
    }
}
