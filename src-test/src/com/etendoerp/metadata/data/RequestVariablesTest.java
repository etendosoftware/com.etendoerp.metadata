/*
 *************************************************************************
 * The contents of this file are subject to the Etendo License
 * (the "License"), you may not use this file except in compliance with
 * the License.
 * You may obtain a copy of the License at
 * https://github.com/etendosoftware/etendo_core/blob/main/legal/Etendo_license.txt
 * Software distributed under the License is distributed on an
 * "AS IS" basis, WITHOUT WARRANTY OF ANY KIND, either express or
 * implied. See the License for the specific language governing rights
 * and limitations under the License.
 * All portions are Copyright © 2021-2026 FUTIT SERVICES, S.L
 * All Rights Reserved.
 * Contributor(s): Futit Services S.L.
 *************************************************************************
 */

package com.etendoerp.metadata.data;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Map;

import static org.junit.Assert.*;

/**
 * Test class for RequestVariables.
 */
@RunWith(MockitoJUnitRunner.class)
public class RequestVariablesTest {
    private static final String TEST_ATTRIBUTES = "testAttribute";
    private static final String VALUE_1 = "value1";
    private static final String VALUE_2 = "value2";
    private static final String CASED_ATTRIBUTE = "TestAttribute";
    private static final String LOWER_CASE_ATTRIBUTE = "testattribute";
    private static final String EXTERNAL_ATTRIBUTE = "externalAttribute";
    private static final String ATTRIBUTES_KEY = "attributesKey";

    @Mock
    private HttpServletRequest mockRequest;

    private RequestVariables requestVariables;

    /**
     * Tests AuthData constructor with all parameters.
     */
    @Before
    public void setUp() {
        requestVariables = new RequestVariables(mockRequest);
    }

    /**
     * Tests RequestVariables constructor and initial state.
     */
    @Test
    public void testConstructor() {
        assertNotNull("RequestVariables should not be null", requestVariables);
        assertNotNull("Cased session attributes should not be null", requestVariables.getCasedSessionAttributes());
        assertTrue("Cased session attributes should be empty initially", requestVariables.getCasedSessionAttributes().isEmpty());
    }

    /**
     * Tests setSessionValue method stores values correctly.
     */
    @Test
    public void testSetSessionValue() {
        String attribute = TEST_ATTRIBUTES;
        String value = "testValue";
        
        requestVariables.setSessionValue(attribute, value);
        
        Map<String, Object> casedAttributes = requestVariables.getCasedSessionAttributes();
        assertTrue("Cased attributes should contain the set attribute", casedAttributes.containsKey(attribute));
        assertEquals("Cased attribute value should match", value, casedAttributes.get(attribute));
    }

    /**
     * Tests setSessionValue method with multiple values.
     */
    @Test
    public void testSetMultipleSessionValues() {
        requestVariables.setSessionValue("attr1", VALUE_1);
        requestVariables.setSessionValue("attr2", VALUE_1);
        requestVariables.setSessionValue("attr3", "value3");
        
        Map<String, Object> casedAttributes = requestVariables.getCasedSessionAttributes();
        assertEquals("Should have 3 attributes", 3, casedAttributes.size());
        assertEquals("First attribute should match", VALUE_1, casedAttributes.get("attr1"));
        assertEquals("Second attribute should match", VALUE_1, casedAttributes.get("attr2"));
        assertEquals("Third attribute should match", "value3", casedAttributes.get("attr3"));
    }

    /**
     * Tests setSessionValue method with null value.
     */
    @Test
    public void testSetSessionValueWithNullValue() {
        String attribute = TEST_ATTRIBUTES;
        
        requestVariables.setSessionValue(attribute, null);
        
        Map<String, Object> casedAttributes = requestVariables.getCasedSessionAttributes();
        assertTrue("Cased attributes should contain the attribute", casedAttributes.containsKey(attribute));
        assertNull("Cased attribute value should be null", casedAttributes.get(attribute));
    }

    /**
     * Tests setSessionValue method overwrites existing values.
     */
    @Test
    public void testSetSessionValueOverwrite() {
        String attribute = TEST_ATTRIBUTES;
        String value1 = VALUE_1;
        String value2 = VALUE_2;
        
        requestVariables.setSessionValue(attribute, value1);
        requestVariables.setSessionValue(attribute, value2);
        
        Map<String, Object> casedAttributes = requestVariables.getCasedSessionAttributes();
        assertEquals("Should have 1 attribute", 1, casedAttributes.size());
        assertEquals("Attribute should have the latest value", value2, casedAttributes.get(attribute));
    }

    /**
     * Tests getCasedSessionAttributes returns a Map instance.
     */
    @Test
    public void testGetCasedSessionAttributesReturnsMap() {
        Map<String, Object> casedAttributes = requestVariables.getCasedSessionAttributes();
        
        assertNotNull("Cased session attributes should not be null", casedAttributes);
        assertTrue("Should be a Map", casedAttributes instanceof Map);
    }

    /**
     * Tests setSessionValue method with empty string value.
     */
    @Test
    public void testSetSessionValueWithEmptyString() {
        String attribute = TEST_ATTRIBUTES;
        String value = "";
        
        requestVariables.setSessionValue(attribute, value);
        
        Map<String, Object> casedAttributes = requestVariables.getCasedSessionAttributes();
        assertTrue("Cased attributes should contain the attribute", casedAttributes.containsKey(attribute));
        assertEquals("Cased attribute value should be empty string", value, casedAttributes.get(attribute));
    }

    /**
     * Tests that cased attributes preserve keys that only differ by case.
     */
    @Test
    public void testSetSessionValuePreservesAttributeCase() {
        requestVariables.setSessionValue(CASED_ATTRIBUTE, VALUE_1);
        requestVariables.setSessionValue(LOWER_CASE_ATTRIBUTE, VALUE_2);

        Map<String, Object> casedAttributes = requestVariables.getCasedSessionAttributes();

        assertEquals("Should keep both case-sensitive attributes", 2, casedAttributes.size());
        assertEquals("Cased attribute should keep its value", VALUE_1, casedAttributes.get(CASED_ATTRIBUTE));
        assertEquals("Lowercase attribute should keep its value", VALUE_2, casedAttributes.get(LOWER_CASE_ATTRIBUTE));
    }

    /**
     * Tests that getCasedSessionAttributes returns the same backing map instance.
     */
    @Test
    public void testGetCasedSessionAttributesReturnsSameInstance() {
        Map<String, Object> firstMap = requestVariables.getCasedSessionAttributes();
        Map<String, Object> secondMap = requestVariables.getCasedSessionAttributes();

        assertSame("Cased session attributes should use one backing map", firstMap, secondMap);
    }

    /**
     * Tests that values added through the returned map remain visible.
     */
    @Test
    public void testReturnedCasedSessionAttributesMapIsLive() {
        Map<String, Object> casedAttributes = requestVariables.getCasedSessionAttributes();

        casedAttributes.put(EXTERNAL_ATTRIBUTE, VALUE_1);

        assertEquals("Externally added attribute should remain visible", VALUE_1,
                requestVariables.getCasedSessionAttributes().get(EXTERNAL_ATTRIBUTE));
    }

    /**
     * Tests that setSessionValue overrides a value previously added to the cased map.
     */
    @Test
    public void testSetSessionValueOverridesValueAddedThroughReturnedMap() {
        requestVariables.getCasedSessionAttributes().put(ATTRIBUTES_KEY, VALUE_1);

        requestVariables.setSessionValue(ATTRIBUTES_KEY, VALUE_2);

        Map<String, Object> casedAttributes = requestVariables.getCasedSessionAttributes();
        assertEquals("Session value should override the value added through the map", VALUE_2,
                casedAttributes.get(ATTRIBUTES_KEY));
    }
}
