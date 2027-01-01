package com.divudi.bean.emr;

import com.divudi.bean.RecordingFacesContext;
import com.divudi.bean.clinical.ClinicalEntityController;
import com.divudi.bean.common.DepartmentController;
import com.divudi.bean.common.InstitutionController;
import com.divudi.bean.common.ItemController;
import com.divudi.bean.common.ServiceController;
import com.divudi.bean.common.SessionController;
import com.divudi.core.entity.Department;
import com.divudi.core.entity.Institution;
import com.divudi.core.entity.Item;
import com.divudi.core.entity.clinical.ClinicalEntity;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Surgeries upload must not create a department or an institution. One
 * unknown name stops the whole sheet.
 */
public class SurgeriesUploadDepartmentCheckTest {

    private final Department loggedDepartment = department("DEPT-A");
    private final Department otherDepartment = department("DEPT-B");
    private final Department numbered = department("99999");
    private final Institution loggedInstitution = institution("INST-A");
    private final Institution otherInstitution = institution("INST-B");

    private final List<Item> savedItems = new ArrayList<>();
    private final List<String> created = new ArrayList<>();
    private RecordingFacesContext facesContext;
    private DataUploadController controller;

    @BeforeEach
    public void setUp() throws Exception {
        facesContext = new RecordingFacesContext();
        facesContext.install();
        controller = new DataUploadController();
        inject("sessionController", new SessionController() {
            @Override
            public Department getDepartment() {
                return loggedDepartment;
            }

            @Override
            public Institution getInstitution() {
                return loggedInstitution;
            }

            @Override
            public com.divudi.core.entity.WebUser getLoggedUser() {
                return null;
            }
        });
        inject("departmentController", new DepartmentController() {
            @Override
            public Department findExistingDepartmentByName(String name, Institution ins) {
                for (Department d : Arrays.asList(loggedDepartment, otherDepartment, numbered)) {
                    if (d.getName().equalsIgnoreCase(name)) {
                        return d;
                    }
                }
                return null;
            }

            @Override
            public Department findAndSaveDepartmentByName(String name) {
                created.add(name);
                return department(name);
            }

            @Override
            public Department findAndSaveDepartmentByName(String name, Institution ins) {
                created.add(name);
                return department(name);
            }
        });
        inject("institutionController", new InstitutionController() {
            @Override
            public Institution findExistingInstitutionByName(String name) {
                return otherInstitution.getName().equals(name) ? otherInstitution : null;
            }

            @Override
            public Institution findAndSaveInstitutionByName(String name) {
                created.add(name);
                return institution(name);
            }
        });
        inject("clinicalEntityController", new ClinicalEntityController() {
            @Override
            public ClinicalEntity findItemByName(String name, Department dept) {
                return null;
            }
        });
        inject("serviceController", new ServiceController() {
            @Override
            public String generateShortCode(String name) {
                return "short";
            }
        });
        inject("itemController", new ItemController() {
            @Override
            public void saveSelected(Item item) {
                savedItems.add(item);
            }
        });
    }

    @AfterEach
    public void tearDown() {
        facesContext.uninstall();
    }

    @Test
    public void codesInTheDepartmentColumnSaveNothing() throws Exception {
        controller.readSurgeriesFromExcel(sheet(
                row("Appendicectomy", "CODE-A", null),
                row("Hernia repair", "CODE-B", null)));

        assertNothingSaved();
        assertEquals(Arrays.asList(
                "Row 2: Department \"CODE-A\" not found",
                "Row 3: Department \"CODE-B\" not found"), controller.getUploadErrors());
        assertEquals(1, facesContext.messages.size());
    }

    @Test
    public void oneBadRowStopsTheGoodRows() throws Exception {
        controller.readSurgeriesFromExcel(sheet(
                row("Cataract", "DEPT-B", "INST-B"),
                row("Hernia repair", "CODE-B", null)));

        assertNothingSaved();
        assertEquals(1, controller.getUploadErrors().size());
    }

    @Test
    public void unknownInstitutionSavesNothing() throws Exception {
        controller.readSurgeriesFromExcel(sheet(row("Cataract", "DEPT-B", "INST-C")));

        assertNothingSaved();
        assertEquals(Arrays.asList("Row 2: Institution \"INST-C\" not found"), controller.getUploadErrors());
    }

    @Test
    public void numberInTheDepartmentColumnIsCheckedAsAName() throws Exception {
        controller.readSurgeriesFromExcel(sheet(row("Cataract", 99998, null)));

        assertNothingSaved();
        assertEquals(Arrays.asList("Row 2: Department \"99998\" not found"), controller.getUploadErrors());

        controller.readSurgeriesFromExcel(sheet(row("Cataract", 99999, null)));

        assertTrue(controller.getUploadErrors().isEmpty());
        assertSame(numbered, savedItems.get(0).getDepartment());
    }

    @Test
    public void emptyCellsUseTheLoggedInDepartmentAndInstitution() throws Exception {
        controller.readSurgeriesFromExcel(sheet(row("Appendicectomy", null, "  ")));

        assertEquals(1, savedItems.size());
        assertSame(loggedDepartment, savedItems.get(0).getDepartment());
        assertSame(loggedInstitution, savedItems.get(0).getInstitution());
    }

    @Test
    public void knownNamesAreSavedAndRowsWithoutANameAreSkipped() throws Exception {
        List<ClinicalEntity> result = controller.readSurgeriesFromExcel(sheet(
                row("Cataract", " DEPT-B ", "INST-B"),
                row(null, "CODE-A", null)));

        assertEquals(1, result.size());
        assertEquals("Cataract", result.get(0).getName());
        assertSame(otherDepartment, result.get(0).getDepartment());
        assertSame(otherInstitution, result.get(0).getInstitution());
        assertTrue(controller.getUploadErrors().isEmpty());
        assertTrue(created.isEmpty());
    }

    private void assertNothingSaved() {
        assertTrue(savedItems.isEmpty());
        assertTrue(created.isEmpty());
    }

    private static Object[] row(Object name, Object department, Object institution) {
        return new Object[]{name, null, null, null, null, department, institution};
    }

    private static InputStream sheet(Object[]... rows) throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            XSSFSheet sheet = workbook.createSheet();
            sheet.createRow(0).createCell(0).setCellValue("Name");
            for (int i = 0; i < rows.length; i++) {
                Row row = sheet.createRow(i + 1);
                for (int c = 0; c < rows[i].length; c++) {
                    Object value = rows[i][c];
                    if (value instanceof Number) {
                        row.createCell(c).setCellValue(((Number) value).doubleValue());
                    } else if (value != null) {
                        row.createCell(c).setCellValue((String) value);
                    }
                }
            }
            workbook.write(out);
            return new ByteArrayInputStream(out.toByteArray());
        }
    }

    private void inject(String fieldName, Object value) throws Exception {
        Field field = DataUploadController.class.getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(controller, value);
    }

    private static Department department(String name) {
        Department d = new Department();
        d.setName(name);
        return d;
    }

    private static Institution institution(String name) {
        Institution i = new Institution();
        i.setName(name);
        return i;
    }
}
