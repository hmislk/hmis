package com.divudi.bean.hr;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.Staff;
import com.divudi.core.facade.StaffFacade;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.primefaces.model.file.UploadedFile;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** A new signature is saved also when the staff member already has one. */
class StaffImageControllerUploadTest {

    private static final byte[] OLD = {1, 2, 3};
    private static final byte[] NEW = {4, 5, 6, 7};

    private final RecordingFacesContext faces = new RecordingFacesContext();
    private final List<Staff> saved = new ArrayList<>();
    private final Staff staff = new Staff();
    private final StaffImageController controller = new StaffImageController();

    @BeforeEach
    void setUp() {
        faces.install();
        staff.setId(5L);
        staff.setPerson(new Person());
        StaffController staffController = new StaffController();
        staffController.setCurrent(staff);
        controller.setStaffController(staffController);
        controller.setStaffFacade(new StaffFacade() {
            @Override
            public void edit(Staff entity) {
                saved.add(entity);
            }
        });
    }

    @AfterEach
    void tearDown() {
        faces.uninstall();
    }

    private static UploadedFile file(String name, String type, InputStreamSource source) {
        return (UploadedFile) Proxy.newProxyInstance(UploadedFile.class.getClassLoader(), new Class<?>[]{UploadedFile.class},
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "getFileName":
                            return name;
                        case "getContentType":
                            return type;
                        case "getInputStream":
                            return source.open();
                        default:
                            throw new UnsupportedOperationException(method.getName());
                    }
                });
    }

    private interface InputStreamSource {

        InputStream open() throws IOException;
    }

    private void hasOldSignature() {
        staff.setBaImage(OLD);
        staff.setFileName("old.png");
        staff.setFileType("image/png");
    }

    @Test
    void newSignatureReplacesTheOldOne() {
        hasOldSignature();
        controller.setFile(file("new.jpg", "image/jpeg", () -> new ByteArrayInputStream(NEW)));

        controller.uploadSignature();

        assertArrayEquals(NEW, staff.getBaImage());
        assertEquals("new.jpg", staff.getFileName());
        assertEquals("image/jpeg", staff.getFileType());
        assertEquals(Arrays.asList(staff), saved);
        assertEquals(Arrays.asList("Signature saved."), faces.messages);
    }

    @Test
    void theFirstSignatureIsSaved() {
        controller.setFile(file("new.png", "image/png", () -> new ByteArrayInputStream(NEW)));

        controller.uploadSignature();

        assertArrayEquals(NEW, staff.getBaImage());
        assertNull(staff.getRetireComments());
        assertEquals(1, saved.size());
    }

    @Test
    void aFileThatCannotBeReadGivesAMessageAndKeepsTheOldSignature() {
        hasOldSignature();
        controller.setFile(file("new.png", "image/png", () -> {
            throw new IOException("test");
        }));

        controller.uploadSignature();

        assertArrayEquals(OLD, staff.getBaImage());
        assertEquals("old.png", staff.getFileName());
        assertEquals(0, saved.size());
        assertEquals(Arrays.asList("The signature was not saved. Please select the file again."), faces.messages);
    }

    @Test
    void noFileGivesAMessage() {
        controller.setFile(null);

        controller.uploadSignature();

        assertEquals(0, saved.size());
        assertEquals(Arrays.asList("Please select an image"), faces.messages);
    }

    @Test
    void thePageOpensAfterTheSignatureIsRemoved() {
        hasOldSignature();

        controller.removeSignature();

        assertEquals(1, saved.size());
        assertNull(controller.getSignatureFromStaffController().getStream());
    }
}
