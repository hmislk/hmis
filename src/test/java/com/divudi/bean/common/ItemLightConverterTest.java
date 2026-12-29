package com.divudi.bean.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.divudi.core.data.ItemLight;
import com.divudi.core.entity.Service;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import javax.faces.component.UIInput;
import javax.faces.component.UISelectOne;
import javax.faces.context.FacesContext;
import javax.faces.model.SelectItem;
import org.junit.jupiter.api.Test;
import org.primefaces.renderkit.SelectOneRenderer;

/**
 * @author H.K. Damith Deshan | hkddrajapaksha@gmail.com
 */
class ItemLightConverterTest {

    private final ItemController.ItemLightConverter converter = new ItemController.ItemLightConverter();

    /** Runs the PrimeFaces check of a submitted value with a fixed option list. */
    private static class StubRenderer extends SelectOneRenderer {

        private final List<SelectItem> options;

        StubRenderer(SelectItem... options) {
            this.options = Arrays.asList(options);
        }

        @Override
        protected List<SelectItem> getSelectItems(FacesContext context, UIInput component) {
            return options;
        }

        @Override
        protected String getSubmitParam(FacesContext context, UISelectOne selectOne) {
            return null;
        }

        List<String> validate(UIInput list, Object oldValue, String submitted) {
            return validateSubmittedValues(null, list, new Object[]{oldValue}, submitted);
        }
    }

    @Test
    void savedItemGivesItsId() {
        assertEquals("12", converter.getAsString(null, null, new ItemLight(12L, "Saved", "S1", 0.0)));
    }

    @Test
    void unsavedItemAndNullGiveNull() {
        assertNull(converter.getAsString(null, null, new ItemLight(new Service())));
        assertNull(converter.getAsString(null, null, null));
    }

    @Test
    void savedItemCanBeSelectedWhenOldValueIsUnsavedItem() {
        UISelectOne list = new UISelectOne();
        list.setConverter(converter);
        ItemLight saved = new ItemLight(12L, "Saved", "S1", 0.0);
        StubRenderer renderer = new StubRenderer(new SelectItem(saved, "Saved"));

        assertEquals(Collections.singletonList("12"),
                renderer.validate(list, new ItemLight(new Service()), "12"));
    }
}
