package com.divudi.bean.hr;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.core.entity.Person;
import com.divudi.core.entity.Staff;
import com.divudi.core.facade.StaffFacade;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A new signature is saved also when the staff member already has one. */
class StaffImageControllerUploadTest {

    private static final byte[] OLD = {1, 2, 3};
    private static final byte[] NEW = {4, 5, 6, 7};

    private final RecordingFacesContext faces = new RecordingFacesContext();
    private final List<Staff> saved = new ArrayList<>();
    private final Staff staff = new Staff();
    private final StaffImageController controller = new StaffImageController();
    private final StaffController staffController = new StaffController();

    @BeforeEach
    void setUp() {
        faces.install();
        staff.setId(5L);
        staff.setPerson(new Person());
        staff.getPerson().setName("First");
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
        assertEquals(Arrays.asList("Signature saved for First."), faces.messages);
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
    void anEmptyFileOrAnotherFileTypeKeepsTheOldSignature() {
        hasOldSignature();
        controller.setFile(file("empty.png", "image/png", () -> new ByteArrayInputStream(new byte[0])));
        controller.uploadSignature();
        controller.setFile(file("list.pdf", "application/pdf", () -> new ByteArrayInputStream(NEW)));
        controller.uploadSignature();
        controller.setFile(file("unknown", null, () -> new ByteArrayInputStream(NEW)));
        controller.uploadSignature();

        assertArrayEquals(OLD, staff.getBaImage());
        assertEquals("old.png", staff.getFileName());
        assertEquals("image/png", staff.getFileType());
        assertEquals(0, saved.size());
        String refused = "The signature was not saved. The file is empty or is not an image.";
        assertEquals(Arrays.asList(refused, refused, refused), faces.messages);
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
        controller.setStaffIdOfPage(controller.getStaffIdOfPage());

        controller.removeSignature();

        assertEquals(1, saved.size());
        assertEquals(Arrays.asList("Signature removed for First."), faces.messages);
        assertNull(controller.getSignatureFromStaffController().getStream());
    }

    @Test
    void removeSendsTheStaffMemberOfThePage() {
        hasOldSignature();
        controller.setStaffIdOfPage(4L);

        controller.removeSignature();

        assertArrayEquals(OLD, staff.getBaImage());
        assertEquals("old.png", staff.getFileName());
        assertEquals(0, saved.size());
        assertEquals(Arrays.asList("Nothing was removed. This page was opened for another staff member. This page now shows First."),
                faces.messages);
    }

    @Test
    void removeWithoutAStaffMemberSavesNothing() {
        staffController.setCurrent(null);
        controller.setStaffIdOfPage(null);

        controller.removeSignature();

        assertEquals(0, saved.size());
        assertEquals(Arrays.asList("Please select staff member"), faces.messages);
    }

    /** Upload sends the staff member of the name box. Remove is in another form, so it sends the id. */
    @Test
    void bothPagesSendTheStaffMember() throws Exception {
        for (String page : new String[]{"institutions", "staff"}) {
            String text = new String(Files.readAllBytes(
                    Paths.get("src/main/webapp/admin", page, "admin_staff_signature.xhtml")), StandardCharsets.UTF_8);
            assertTrue(formOf(text, "uploadSignature()").contains("completeStaff value=\"#{staffController.current}\""), page);
            assertTrue(formOf(text, "removeSignature()").contains("<h:inputHidden value=\"#{staffImageController.staffIdOfPage}\""), page);
        }
    }

    private static String formOf(String page, String action) {
        int button = page.indexOf(action);
        return page.substring(page.lastIndexOf("<h:form", button), page.indexOf("</h:form>", button));
    }
}
