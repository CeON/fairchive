package edu.harvard.iq.dataverse.license;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import javax.faces.component.UIComponent;
import javax.faces.validator.ValidatorException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * @author madryk
 */
@ExtendWith(MockitoExtension.class)
public class LicenseListingPageTest {

	
	// -------------------- TESTS --------------------
    
    @Test
    public void validateProperLicenseUrl() {
    	//given
    	LicenseListingPage page = new LicenseListingPage();
    	
    	//when
    	
    	//then
    	assertDoesNotThrow(() -> page.validateLicenseUrl(null, null, "https://some.url"));
    	assertDoesNotThrow(() -> page.validateLicenseUrl(null, null, "http://some.url"));
    }
    
    @Test
    public void validateWrongLicenseUrl() {
    	//given
    	LicenseListingPage page = new LicenseListingPage();
    	UIComponent uiComponent = mock(UIComponent.class);
    	
    	//when
    	when(uiComponent.getId()).thenReturn("testComponentId");
    	
    	//then
    	assertThrows(ValidatorException.class, () -> page.validateLicenseUrl(null, uiComponent, "some.url"));
    }

    @Test
    public void validateProperSPDXIdentifier() {
    	//given
    	LicenseListingPage page = new LicenseListingPage();
    	
    	//when
    	
    	//then
    	assertDoesNotThrow(() -> page.validateSpdxIdentifier(null, null, "PROPER-SPDX+Identifier.10"));
    }
    
    @Test
    public void validateWrongSPDXIdentifier() {
    	//given
    	LicenseListingPage page = new LicenseListingPage();
    	
    	//when
    	
    	//then
    	assertThrows(ValidatorException.class, () -> page.validateSpdxIdentifier(null, null, "WRONG identifier"));
    	assertThrows(ValidatorException.class, () -> page.validateSpdxIdentifier(null, null, "WRONG/identifier"));
    	assertThrows(ValidatorException.class, () -> page.validateSpdxIdentifier(null, null, "WRONG(identifier"));
    	assertThrows(ValidatorException.class, () -> page.validateSpdxIdentifier(null, null, "WRONG)identifier"));
    	assertThrows(ValidatorException.class, () -> page.validateSpdxIdentifier(null, null, "WRONG,identifier"));
    	assertThrows(ValidatorException.class, () -> page.validateSpdxIdentifier(null, null, "WRONG<identifier"));
    	assertThrows(ValidatorException.class, () -> page.validateSpdxIdentifier(null, null, "WRONG>identifier"));
    	assertThrows(ValidatorException.class, () -> page.validateSpdxIdentifier(null, null, "WRONG=identifier"));
    	assertThrows(ValidatorException.class, () -> page.validateSpdxIdentifier(null, null, "WRONG%identifier"));
    	assertThrows(ValidatorException.class, () -> page.validateSpdxIdentifier(null, null, "WRONG!identifier"));
    	assertThrows(ValidatorException.class, () -> page.validateSpdxIdentifier(null, null, "WRONG`identifier"));
    	assertThrows(ValidatorException.class, () -> page.validateSpdxIdentifier(null, null, "WRONG@identifier"));
    	assertThrows(ValidatorException.class, () -> page.validateSpdxIdentifier(null, null, "WRONG#identifier"));
    	assertThrows(ValidatorException.class, () -> page.validateSpdxIdentifier(null, null, "WRONG^identifier"));
    	assertThrows(ValidatorException.class, () -> page.validateSpdxIdentifier(null, null, "WRONG&identifier"));
    	assertThrows(ValidatorException.class, () -> page.validateSpdxIdentifier(null, null, "WRONG*identifier"));
    	assertThrows(ValidatorException.class, () -> page.validateSpdxIdentifier(null, null, "WRONG_identifier"));
    	assertThrows(ValidatorException.class, () -> page.validateSpdxIdentifier(null, null, "WRONG{identifier"));
    	assertThrows(ValidatorException.class, () -> page.validateSpdxIdentifier(null, null, "WRONG}identifier"));
    	assertThrows(ValidatorException.class, () -> page.validateSpdxIdentifier(null, null, "WRONG|identifier"));
    	assertThrows(ValidatorException.class, () -> page.validateSpdxIdentifier(null, null, "WRONG\\identifier"));
    	assertThrows(ValidatorException.class, () -> page.validateSpdxIdentifier(null, null, "WRONG\"identifier"));
    	assertThrows(ValidatorException.class, () -> page.validateSpdxIdentifier(null, null, "WRONG:identifier"));
    	assertThrows(ValidatorException.class, () -> page.validateSpdxIdentifier(null, null, "WRONG;identifier"));
    	assertThrows(ValidatorException.class, () -> page.validateSpdxIdentifier(null, null, "WRONG?identifier"));
    	assertThrows(ValidatorException.class, () -> page.validateSpdxIdentifier(null, null, "WRONG'identifier"));
    	assertThrows(ValidatorException.class, () -> page.validateSpdxIdentifier(null, null, "WRONG]identifier"));
    	assertThrows(ValidatorException.class, () -> page.validateSpdxIdentifier(null, null, "WRONG[identifier"));
    }

}
