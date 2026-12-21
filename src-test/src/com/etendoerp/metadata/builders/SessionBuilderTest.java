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
package com.etendoerp.metadata.builders;

import static com.etendoerp.metadata.MetadataTestConstants.CLIENT_ID;
import static com.etendoerp.metadata.MetadataTestConstants.CURRENT_CLIENT;
import static com.etendoerp.metadata.MetadataTestConstants.CURRENT_ORGANIZATION;
import static com.etendoerp.metadata.MetadataTestConstants.CURRENT_ROLE;
import static com.etendoerp.metadata.MetadataTestConstants.CURRENT_WAREHOUSE;
import static com.etendoerp.metadata.MetadataTestConstants.DATABASE_ERROR;
import static com.etendoerp.metadata.MetadataTestConstants.LANGUAGE_CODE;
import static com.etendoerp.metadata.MetadataTestConstants.ORGANIZATIONS;
import static com.etendoerp.metadata.MetadataTestConstants.ORG_ID;
import static com.etendoerp.metadata.MetadataTestConstants.ROLES;
import static com.etendoerp.metadata.MetadataTestConstants.ROLE_ID;
import static com.etendoerp.metadata.MetadataTestConstants.USER_ID;
import static com.etendoerp.metadata.MetadataTestConstants.WAREHOUSES;
import static com.etendoerp.metadata.MetadataTestConstants.WAREHOUSE_ID;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.codehaus.jettison.json.JSONArray;
import org.codehaus.jettison.json.JSONException;
import org.codehaus.jettison.json.JSONObject;
import org.hibernate.Session;
import org.hibernate.query.Query;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import org.openbravo.dal.core.OBContext;
import org.openbravo.dal.security.OrganizationStructureProvider;
import org.openbravo.dal.service.OBDal;
import org.openbravo.erpCommon.utility.DimensionDisplayUtility;
import org.openbravo.erpCommon.utility.OBLedgerUtils;
import org.openbravo.model.ad.access.Role;
import org.openbravo.model.ad.access.RoleOrganization;
import org.openbravo.model.ad.access.User;
import org.openbravo.model.ad.access.UserRoles;
import org.openbravo.model.ad.system.Client;
import org.openbravo.model.ad.system.ClientInformation;
import org.openbravo.model.ad.system.Language;

import org.openbravo.model.ad.utility.Image;
import org.openbravo.model.common.enterprise.Organization;
import org.openbravo.model.common.enterprise.Warehouse;

import com.etendoerp.metadata.utils.BrandingLogos;
import com.etendoerp.metadata.utils.Utils;
import com.smf.securewebservices.utils.SecureWebServicesUtils;

/**
 * Test class for SessionBuilder.
 * This class tests the functionality of the SessionBuilder, ensuring it can build session
 * information correctly and handle various scenarios including error cases.
 */
@MockitoSettings(strictness = Strictness.LENIENT)
@ExtendWith(MockitoExtension.class)
class SessionBuilderTest {

  private static final String ATTRIBUTES = "attributes";
  private static final String IMAGE_ID = "menu-image-id";
  private static final long IMAGE_VERSION = 1_700_000_000_000L;
  private static final String KEY_ACCT_CENTRALLY = "$IsAcctDimCentrally";
  private static final String KEY_BP_APP_L = "$Element_BP_APP_L";
  private static final String KEY_PR_APP_L = "$Element_PR_APP_L";
  private static final String ORG1_ID = "org1-id";
  private static final String ORG2_ID = "org2-id";
  private static final String CLIENT1_ID = "client1-id";
  private static final String CLIENT2_ID = "client2-id";
  private static final String WAREHOUSE1_ID = "warehouse1-id";
  private static final String WAREHOUSE2_ID = "warehouse2-id";
  private static final String ORG_IDS_PARAM = "orgIds";
  private static final String CLIENT_ID_PARAM = "clientId";
  private static final String PASSWORD_EXPIRED = "passwordExpired";
  private static final String CURRENT_LANGUAGE = "currentLanguage";
  private static final String YES = "Y";
  private static final String NO = "N";
  private static final String ACCT_SCHEMA_ID = "acct-schema-id";
  private static final String ELEMENT_ORGANIZATION = "OO";
  private static final String ELEMENT_BUSINESS_PARTNER = "BP";
  private static final String ELEMENT_CAMPAIGN = "MC";
  private static final String ELEMENT_KEY_PREFIX = "$Element_";
  private static final String KEY_ELEMENT_OO = ELEMENT_KEY_PREFIX + ELEMENT_ORGANIZATION;
  private static final String KEY_ELEMENT_BP = ELEMENT_KEY_PREFIX + ELEMENT_BUSINESS_PARTNER;
  private static final String KEY_ELEMENT_MC = ELEMENT_KEY_PREFIX + ELEMENT_CAMPAIGN;

  @Mock
  private OBContext obContext;

  @Mock
  private User user;

  @Mock
  private Role role;

  @Mock
  private Organization organization;

  @Mock
  private Client client;

  @Mock
  private Warehouse warehouse;

  @Mock
  private Language language;

  @Mock
  private UserRoles userRole1;

  @Mock
  private UserRoles userRole2;

  @Mock
  private Role role1;

  @Mock
  private Role role2;

  @Mock
  private Client client1;

  @Mock
  private Client client2;

  @Mock
  private RoleOrganization roleOrg1;

  @Mock
  private RoleOrganization roleOrg2;

  @Mock
  private Organization org1;

  @Mock
  private Organization org2;

  @Mock
  private Warehouse warehouse1;

  @Mock
  private Warehouse warehouse2;

  @Mock
  private Organization warehouseOrg1;

  @Mock
  private Organization warehouseOrg2;

  @Mock
  private OrganizationStructureProvider osp;

  @Mock
  private OBDal obDal;

  @Mock
  private Session session;

  @Mock
  private Query<UserRoles> rolesQuery;

  @Mock
  private Query<Warehouse> warehousesQuery;

  @Mock
  private Query<String> elementTypesQuery;

  private MockedStatic<OBDal> obDalStatic;

  /**
   * Sets up the necessary mocks and their behaviors before each test.
   */
  @BeforeEach
  void setUp() {
    SessionBuilder.clearRolesCache();

    // Setup basic context mocks
    when(obContext.getUser()).thenReturn(user);
    when(obContext.getRole()).thenReturn(role);
    when(obContext.getCurrentOrganization()).thenReturn(organization);
    when(obContext.getCurrentClient()).thenReturn(client);
    when(obContext.getWarehouse()).thenReturn(warehouse);
    when(obContext.getLanguage()).thenReturn(language);

    // Setup basic entity properties
    when(user.getId()).thenReturn(USER_ID);
    when(role.getId()).thenReturn(ROLE_ID);
    when(organization.getId()).thenReturn(ORG_ID);
    when(client.getId()).thenReturn(CLIENT_ID);
    when(warehouse.getId()).thenReturn(WAREHOUSE_ID);
    when(warehouse.getOrganization()).thenReturn(org1);
    when(language.getLanguage()).thenReturn(LANGUAGE_CODE);

    // validateWarehouseForOrg needs the context role's org list
    when(role.getADRoleOrganizationList()).thenReturn(Arrays.asList(roleOrg1));

    // Mock the HQL join-fetch query that replaces user.getADUserRolesList()
    obDalStatic = mockStatic(OBDal.class);
    obDalStatic.when(OBDal::getInstance).thenReturn(obDal);
    when(obDal.getSession()).thenReturn(session);
    when(session.createQuery(anyString(), eq(UserRoles.class))).thenReturn(rolesQuery);
    when(rolesQuery.setParameter(anyString(), any())).thenReturn(rolesQuery);
    when(rolesQuery.list()).thenReturn(Arrays.asList(userRole1, userRole2));

    // Mock the warehouse query (now queries Warehouse directly, not OrgWarehouse)
    when(session.createQuery(anyString(), eq(Warehouse.class))).thenReturn(warehousesQuery);
    when(warehousesQuery.setParameter(anyString(), any())).thenReturn(warehousesQuery);
    when(warehousesQuery.list()).thenReturn(Arrays.asList(warehouse1, warehouse2));

    // Setup user roles
    when(userRole1.getRole()).thenReturn(role1);
    when(userRole2.getRole()).thenReturn(role2);

    // Setup roles
    when(role1.getId()).thenReturn("role1-id");
    when(role1.get(eq(Role.PROPERTY_NAME), any(), eq("role1-id"))).thenReturn("Role 1");
    when(role1.getClient()).thenReturn(client1);
    when(role1.getADRoleOrganizationList()).thenReturn(Arrays.asList(roleOrg1));

    when(role2.getId()).thenReturn("role2-id");
    when(role2.get(eq(Role.PROPERTY_NAME), any(), eq("role2-id"))).thenReturn("Role 2");
    when(role2.getClient()).thenReturn(client2);
    when(role2.getADRoleOrganizationList()).thenReturn(Arrays.asList(roleOrg2));

    // Setup clients
    when(client1.getId()).thenReturn("client1-id");
    when(client1.get(eq(Client.PROPERTY_NAME), any(), eq("client1-id"))).thenReturn("Client 1");
    when(client2.getId()).thenReturn("client2-id");
    when(client2.get(eq(Client.PROPERTY_NAME), any(), eq("client2-id"))).thenReturn("Client 2");

    // Setup role organizations
    when(roleOrg1.getOrganization()).thenReturn(org1);
    when(roleOrg2.getOrganization()).thenReturn(org2);

    // Setup organizations
    when(org1.getId()).thenReturn(ORG1_ID);
    when(org1.get(eq(Organization.PROPERTY_NAME), any(), eq(ORG1_ID))).thenReturn("Organization 1");
    when(org2.getId()).thenReturn(ORG2_ID);
    when(org2.get(eq(Organization.PROPERTY_NAME), any(), eq(ORG2_ID))).thenReturn("Organization 2");

    // Setup warehouses with their owning organizations (for natural tree distribution)
    when(warehouse1.getId()).thenReturn("warehouse1-id");
    when(warehouse1.get(eq(Warehouse.PROPERTY_NAME), any(), eq("warehouse1-id"))).thenReturn("Warehouse 1");
    when(warehouse1.getOrganization()).thenReturn(warehouseOrg1);
    when(warehouseOrg1.getId()).thenReturn(ORG1_ID);

    when(warehouse2.getId()).thenReturn("warehouse2-id");
    when(warehouse2.get(eq(Warehouse.PROPERTY_NAME), any(), eq("warehouse2-id"))).thenReturn("Warehouse 2");
    when(warehouse2.getOrganization()).thenReturn(warehouseOrg2);
    when(warehouseOrg2.getId()).thenReturn(ORG2_ID);

    // Setup OrganizationStructureProvider for descendant-tree distribution
    when(obContext.getOrganizationStructureProvider(anyString())).thenReturn(osp);
    // Each org's descendant tree contains (at least) its own id (warehouse matches its own org)
    when(osp.getChildTree(ORG1_ID, true)).thenReturn(Set.of(ORG1_ID));
    when(osp.getChildTree(ORG2_ID, true)).thenReturn(Set.of(ORG2_ID));
  }

  @AfterEach
  void tearDown() {
    obDalStatic.close();
    SessionBuilder.clearRolesCache();
  }


  /**
   * Verifies that toJSON builds a complete session JSON using a fully populated OBContext.
   *
   * @throws JSONException if JSON operations fail during assertions or building
   */
  @Test
  void testToJSONSuccessful() throws JSONException {
    try (MockedStatic<OBContext> obContextStatic = mockStatic(OBContext.class);
         MockedStatic<Utils> utilsStatic = mockStatic(Utils.class)) {

      obContextStatic.when(OBContext::getOBContext).thenReturn(obContext);

      // Mock Utils.getJsonObject calls
      JSONObject userJson = new JSONObject().put("id", USER_ID);
      JSONObject roleJson = new JSONObject().put("id", ROLE_ID);
      JSONObject clientJson = new JSONObject().put("id", CLIENT_ID);
      JSONObject orgJson = new JSONObject().put("id", ORG_ID);
      JSONObject warehouseJson = new JSONObject().put("id", WAREHOUSE_ID);

      utilsStatic.when(() -> Utils.getJsonObject(user)).thenReturn(userJson);
      utilsStatic.when(() -> Utils.getJsonObject(role)).thenReturn(roleJson);
      utilsStatic.when(() -> Utils.getJsonObject(client)).thenReturn(clientJson);
      utilsStatic.when(() -> Utils.getJsonObject(organization)).thenReturn(orgJson);
      utilsStatic.when(() -> Utils.getJsonObject(warehouse)).thenReturn(warehouseJson);

      SessionBuilder sessionBuilder = new SessionBuilder();
      JSONObject result = sessionBuilder.toJSON();

      assertNotNull(result);
      assertTrue(result.has("user"));
      assertTrue(result.has(CURRENT_ROLE));
      assertTrue(result.has(CURRENT_CLIENT));
      assertTrue(result.has(CURRENT_ORGANIZATION));
      assertTrue(result.has(CURRENT_WAREHOUSE));
      assertTrue(result.has(ROLES));
      assertTrue(result.has("languages"));

      assertEquals(USER_ID, result.getJSONObject("user").getString("id"));
      assertEquals(ROLE_ID, result.getJSONObject(CURRENT_ROLE).getString("id"));
      assertEquals(CLIENT_ID, result.getJSONObject(CURRENT_CLIENT).getString("id"));
      assertEquals(ORG_ID, result.getJSONObject(CURRENT_ORGANIZATION).getString("id"));
      assertEquals(WAREHOUSE_ID, result.getJSONObject(CURRENT_WAREHOUSE).getString("id"));

      JSONArray roles = result.getJSONArray(ROLES);
      assertEquals(2, roles.length());

      // The role tree must come from a single batched query, not per-role lazy navigation
      verify(session, times(1)).createQuery(anyString(), eq(UserRoles.class));
      // Warehouses are batched per client: the two roles belong to two different clients
      verify(session, times(2)).createQuery(anyString(), eq(Warehouse.class));
    }
  }

  /**
   * Regression test: a warehouse that belongs to neither the current role nor the current
   * organization (e.g. a stale token issued before switching to a role/org that has no
   * warehouses of its own) must resolve to no warehouse at all in the session response - never
   * to that unrelated warehouse as-is. This is what made "Oficina" (belonging to org "0") keep
   * reappearing as the current warehouse for a role whose own organization has none.
   *
   * @throws JSONException if JSON operations fail during assertions or building
   */
  @Test
  void testToJSONWarehouseNotBelongingToOrgOrRoleResolvesToNull() throws JSONException {
    // The context's warehouse belongs to org1, but the role's own organizations don't include
    // org1, and the current organization owns/descends-from no warehouses of its own (regardless
    // of any AD_ORG_WAREHOUSE assignment it might have to an unrelated one).
    when(role.getADRoleOrganizationList()).thenReturn(Arrays.asList(roleOrg2));
    when(roleOrg2.getOrganization()).thenReturn(org2);
    when(org2.getId()).thenReturn(ORG2_ID);

    try (MockedStatic<OBContext> obContextStatic = mockStatic(OBContext.class);
         MockedStatic<Utils> utilsStatic = mockStatic(Utils.class);
         MockedStatic<SecureWebServicesUtils> swsUtilsStatic = mockStatic(SecureWebServicesUtils.class)) {

      obContextStatic.when(OBContext::getOBContext).thenReturn(obContext);
      utilsStatic.when(() -> Utils.getJsonObject(any())).thenReturn(new JSONObject());
      utilsStatic.when(() -> Utils.getJsonObject(null)).thenReturn(null);
      swsUtilsStatic.when(() -> SecureWebServicesUtils.getOrganizationWarehouses(organization))
          .thenReturn(Collections.emptyList());

      SessionBuilder sessionBuilder = new SessionBuilder();
      JSONObject result = sessionBuilder.toJSON();

      assertNotNull(result);
      assertTrue(result.isNull(CURRENT_WAREHOUSE) || !result.has(CURRENT_WAREHOUSE),
          "An unrelated warehouse must never be returned as the current warehouse");
    }
  }


  /**
   * Verifies that toJSON handles a user without roles and returns an empty roles array.
   *
   * @throws JSONException if JSON operations fail during assertions or building
   */
  @Test
  void testToJSONWithEmptyUserRoles() throws JSONException {
    when(rolesQuery.list()).thenReturn(Collections.emptyList());

    try (MockedStatic<OBContext> obContextStatic = mockStatic(OBContext.class);
         MockedStatic<Utils> utilsStatic = mockStatic(Utils.class)) {

      obContextStatic.when(OBContext::getOBContext).thenReturn(obContext);

      // Mock Utils.getJsonObject calls
      utilsStatic.when(() -> Utils.getJsonObject(any())).thenReturn(new JSONObject());

      SessionBuilder sessionBuilder = new SessionBuilder();
      JSONObject result = sessionBuilder.toJSON();

      assertNotNull(result);
      JSONArray roles = result.getJSONArray(ROLES);
      assertEquals(0, roles.length());
    }
  }

  /**
   * Test JSON generation with null context values.
   */
  @Test
  void testToJSONWithNullContextValues() {
    when(obContext.getUser()).thenReturn(null);
    when(obContext.getRole()).thenReturn(null);
    when(obContext.getCurrentOrganization()).thenReturn(null);
    when(obContext.getCurrentClient()).thenReturn(null);
    when(obContext.getWarehouse()).thenReturn(null);

    try (MockedStatic<OBContext> obContextStatic = mockStatic(OBContext.class);
         MockedStatic<Utils> utilsStatic = mockStatic(Utils.class)) {

      obContextStatic.when(OBContext::getOBContext).thenReturn(obContext);
      utilsStatic.when(() -> Utils.getJsonObject(null)).thenReturn(new JSONObject());

      SessionBuilder sessionBuilder = new SessionBuilder();
      JSONObject result = sessionBuilder.toJSON();

      assertNotNull(result);
      assertTrue(result.has("user"));
      assertTrue(result.has(CURRENT_ROLE));
      assertTrue(result.has(CURRENT_CLIENT));
      assertTrue(result.has(CURRENT_ORGANIZATION));
      assertTrue(result.has(CURRENT_WAREHOUSE));
      assertTrue(result.has(ROLES));
      assertTrue(result.has("languages"));
    }
  }

  /**
   * Ensures getRoles handles runtime exceptions (e.g., database failures) and returns an empty roles array instead of failing.
   *
   * @throws JSONException if JSON operations fail during assertions or building
   */
  @Test
  void testGetRolesHandlesExceptionGracefully() throws JSONException {
    when(rolesQuery.list()).thenThrow(new RuntimeException(DATABASE_ERROR));

    try (MockedStatic<OBContext> obContextStatic = mockStatic(OBContext.class);
         MockedStatic<Utils> utilsStatic = mockStatic(Utils.class)) {

      obContextStatic.when(OBContext::getOBContext).thenReturn(obContext);
      utilsStatic.when(() -> Utils.getJsonObject(any())).thenReturn(new JSONObject());

      SessionBuilder sessionBuilder = new SessionBuilder();
      JSONObject result = sessionBuilder.toJSON();

      assertNotNull(result);
      JSONArray roles = result.getJSONArray(ROLES);
      assertEquals(0, roles.length());
    }
  }


  /**
   * Ensures organization retrieval per role handles exceptions and results in an empty organizations
   * array for the affected role, while the other role (with an independent organization tree) is
   * unaffected.
   *
   * @throws JSONException if JSON operations fail during assertions or building
   */
  @Test
  void testGetOrganizationsHandlesExceptionGracefully() throws JSONException {
    when(role1.getADRoleOrganizationList()).thenThrow(new RuntimeException(DATABASE_ERROR));

    try (MockedStatic<OBContext> obContextStatic = mockStatic(OBContext.class);
         MockedStatic<Utils> utilsStatic = mockStatic(Utils.class)) {

      obContextStatic.when(OBContext::getOBContext).thenReturn(obContext);
      utilsStatic.when(() -> Utils.getJsonObject(any())).thenReturn(new JSONObject());

      SessionBuilder sessionBuilder = new SessionBuilder();
      JSONObject result = sessionBuilder.toJSON();

      assertNotNull(result);
      JSONArray roles = result.getJSONArray(ROLES);
      assertEquals(2, roles.length());

      // The role with exception should have empty organizations array
      boolean foundRoleWithEmptyOrgs = false;
      boolean foundRoleWithWarehouses = false;
      for (int i = 0; i < roles.length(); i++) {
        JSONObject roleObj = roles.getJSONObject(i);
        if (roleObj.has(ORGANIZATIONS) && roleObj.getJSONArray(ORGANIZATIONS).length() == 0) {
          foundRoleWithEmptyOrgs = true;
        }
        if (roleObj.has(ORGANIZATIONS) && roleObj.getJSONArray(ORGANIZATIONS).length() > 0) {
          JSONObject orgObj = roleObj.getJSONArray(ORGANIZATIONS).getJSONObject(0);
          if (orgObj.has(WAREHOUSES) && orgObj.getJSONArray(WAREHOUSES).length() > 0) {
            foundRoleWithWarehouses = true;
          }
        }
      }
      assertTrue(foundRoleWithEmptyOrgs);
      // role2's organization tree is independent of role1's failure and must still resolve warehouses
      assertTrue(foundRoleWithWarehouses);
    }
  }


  /**
   * Ensures that when the batched warehouse query fails, every organization gets an empty
   * warehouses array while role and organization data remain intact.
   *
   * @throws JSONException if JSON operations fail during assertions or building
   */
  @Test
  void testGetWarehousesHandlesExceptionGracefully() throws JSONException {
    when(warehousesQuery.list()).thenThrow(new RuntimeException(DATABASE_ERROR));

    try (MockedStatic<OBContext> obContextStatic = mockStatic(OBContext.class);
         MockedStatic<Utils> utilsStatic = mockStatic(Utils.class)) {

      obContextStatic.when(OBContext::getOBContext).thenReturn(obContext);
      utilsStatic.when(() -> Utils.getJsonObject(any())).thenReturn(new JSONObject());

      SessionBuilder sessionBuilder = new SessionBuilder();
      JSONObject result = sessionBuilder.toJSON();

      assertNotNull(result);
      JSONArray roles = result.getJSONArray(ROLES);
      assertEquals(2, roles.length());

      for (int i = 0; i < roles.length(); i++) {
        JSONObject roleObj = roles.getJSONObject(i);
        JSONArray orgs = roleObj.getJSONArray(ORGANIZATIONS);
        assertEquals(1, orgs.length());
        JSONObject orgObj = orgs.getJSONObject(0);
        assertTrue(orgObj.has(WAREHOUSES));
        assertEquals(0, orgObj.getJSONArray(WAREHOUSES).length());
      }
    }
  }

  /**
   * Ensures that a role whose organization list cannot be read does not prevent other roles'
   * organizations from being resolved when the warehouse batch collects organization ids.
   *
   * @throws JSONException if JSON operations fail during assertions or building
   */
  @Test
  void testWarehouseBatchIsolatesPerRoleOrganizationFailures() throws JSONException {
    when(role1.getADRoleOrganizationList()).thenThrow(new RuntimeException(DATABASE_ERROR));

    try (MockedStatic<OBContext> obContextStatic = mockStatic(OBContext.class);
         MockedStatic<Utils> utilsStatic = mockStatic(Utils.class)) {

      obContextStatic.when(OBContext::getOBContext).thenReturn(obContext);
      utilsStatic.when(() -> Utils.getJsonObject(any())).thenReturn(new JSONObject());

      SessionBuilder sessionBuilder = new SessionBuilder();
      sessionBuilder.toJSON();

      // Only org2's id (role1's org list could not be read) should reach the batch query
      verify(warehousesQuery).setParameter(eq("orgIds"), eq(Collections.singleton(ORG2_ID)));
    }
  }

  /**
   * Regression test: a warehouse owned by an organization that is only an ANCESTOR of a role's
   * granted organization (org "0", the {@code *} org, is defined as an ancestor of every
   * organization - see {@code OrganizationStructureProvider#isInNaturalTree}) must never be
   * attributed to that role. Distribution must be based on the role's org's descendant subtree
   * ({@code getChildTree}), not its natural tree ({@code getChildTree} + ancestors), or any
   * warehouse owned by org "0" would leak into every role regardless of actual access.
   *
   * @throws JSONException if JSON operations fail during assertions or building
   */
  @Test
  void testWarehouseFromAncestorOrgIsNotAttributedToRole() throws JSONException {
    Warehouse ancestorOrgWarehouse = org.mockito.Mockito.mock(Warehouse.class);
    Organization ancestorOrg = org.mockito.Mockito.mock(Organization.class);
    when(ancestorOrg.getId()).thenReturn("ancestor-org-id");
    when(ancestorOrgWarehouse.getId()).thenReturn("ancestor-warehouse-id");
    when(ancestorOrgWarehouse.getOrganization()).thenReturn(ancestorOrg);

    when(warehousesQuery.list()).thenReturn(Arrays.asList(warehouse1, warehouse2, ancestorOrgWarehouse));
    // org1's descendant tree does not include the ancestor org - only itself, as set up above
    when(osp.getChildTree(ORG1_ID, true)).thenReturn(Set.of(ORG1_ID));

    try (MockedStatic<OBContext> obContextStatic = mockStatic(OBContext.class);
         MockedStatic<Utils> utilsStatic = mockStatic(Utils.class)) {

      obContextStatic.when(OBContext::getOBContext).thenReturn(obContext);
      utilsStatic.when(() -> Utils.getJsonObject(any())).thenReturn(new JSONObject());

      SessionBuilder sessionBuilder = new SessionBuilder();
      JSONObject result = sessionBuilder.toJSON();

      JSONArray roles = result.getJSONArray(ROLES);
      for (int i = 0; i < roles.length(); i++) {
        JSONObject roleObj = roles.getJSONObject(i);
        JSONArray orgs = roleObj.getJSONArray(ORGANIZATIONS);
        for (int j = 0; j < orgs.length(); j++) {
          JSONArray warehouses = orgs.getJSONObject(j).getJSONArray(WAREHOUSES);
          for (int k = 0; k < warehouses.length(); k++) {
            assertTrue(!"ancestor-warehouse-id".equals(warehouses.getJSONObject(k).getString("id")),
                "Warehouse owned by an ancestor-only org must not be attributed to any role");
          }
        }
      }
    }
  }

  /**
   * Verifies that a second toJSON() call for the same user reuses the cached roles tree instead
   * of issuing the HQL queries again.
   *
   * @throws JSONException if JSON operations fail during assertions or building
   */
  @Test
  void testRolesAreCachedAcrossCalls() throws JSONException {
    try (MockedStatic<OBContext> obContextStatic = mockStatic(OBContext.class);
         MockedStatic<Utils> utilsStatic = mockStatic(Utils.class)) {

      obContextStatic.when(OBContext::getOBContext).thenReturn(obContext);
      utilsStatic.when(() -> Utils.getJsonObject(any())).thenReturn(new JSONObject());

      SessionBuilder sessionBuilder = new SessionBuilder();
      JSONObject first = sessionBuilder.toJSON();
      JSONObject second = sessionBuilder.toJSON();

      assertEquals(first.getJSONArray(ROLES).length(), second.getJSONArray(ROLES).length());
      verify(session, times(1)).createQuery(anyString(), eq(UserRoles.class));
    }
  }

  /**
   * Verifies that clearRolesCache() forces the roles tree to be rebuilt from the database again.
   *
   * @throws JSONException if JSON operations fail during assertions or building
   */
  @Test
  void testClearRolesCacheForcesRebuild() throws JSONException {
    try (MockedStatic<OBContext> obContextStatic = mockStatic(OBContext.class);
         MockedStatic<Utils> utilsStatic = mockStatic(Utils.class)) {

      obContextStatic.when(OBContext::getOBContext).thenReturn(obContext);
      utilsStatic.when(() -> Utils.getJsonObject(any())).thenReturn(new JSONObject());

      SessionBuilder sessionBuilder = new SessionBuilder();
      sessionBuilder.toJSON();
      SessionBuilder.clearRolesCache();
      sessionBuilder.toJSON();

      verify(session, times(2)).createQuery(anyString(), eq(UserRoles.class));
    }
  }

  /**
   * Verifies that when the client is configured for centralized accounting
   * dimensions, {@code toJSON()} emits {@code attributes} containing
   * {@code $IsAcctDimCentrally="Y"} together with the per-dimension session
   * vars produced by {@link DimensionDisplayUtility#getAccountingDimensionConfiguration}.
   *
   * @throws JSONException if JSON operations fail during assertions or building
   */
  @Test
  void testToJSONIncludesAcctDimSessionAttributesWhenCentralized() throws JSONException {
    when(client.isAcctdimCentrallyMaintained()).thenReturn(true);

    Map<String, String> acctMap = new HashMap<>();
    acctMap.put(KEY_BP_APP_L, "Y");
    acctMap.put(KEY_PR_APP_L, "N");

    try (MockedStatic<OBContext> obContextStatic = mockStatic(OBContext.class);
         MockedStatic<Utils> utilsStatic = mockStatic(Utils.class);
         MockedStatic<DimensionDisplayUtility> dimStatic = mockStatic(DimensionDisplayUtility.class)) {

      obContextStatic.when(OBContext::getOBContext).thenReturn(obContext);
      utilsStatic.when(() -> Utils.getJsonObject(any())).thenReturn(new JSONObject());
      dimStatic.when(() -> DimensionDisplayUtility.getAccountingDimensionConfiguration(client))
          .thenReturn(acctMap);

      SessionBuilder sessionBuilder = new SessionBuilder();
      JSONObject result = sessionBuilder.toJSON();

      assertNotNull(result);
      assertTrue(result.has(ATTRIBUTES));
      JSONObject attributes = result.getJSONObject(ATTRIBUTES);
      assertEquals("Y", attributes.getString(KEY_ACCT_CENTRALLY));
      assertEquals("Y", attributes.getString(KEY_BP_APP_L));
      assertEquals("N", attributes.getString(KEY_PR_APP_L));
    }
  }

  /**
   * Verifies that when the client uses decentralized accounting dimensions,
   * {@code attributes} carries {@code $IsAcctDimCentrally="N"} and does not
   * include the centralized per-(dim,doctype,level) keys.
   *
   * @throws JSONException if JSON operations fail during assertions or building
   */
  @Test
  void testToJSONOmitsCentralizedAttributesWhenDecentralized() throws JSONException {
    when(client.isAcctdimCentrallyMaintained()).thenReturn(false);

    try (MockedStatic<OBContext> obContextStatic = mockStatic(OBContext.class);
         MockedStatic<Utils> utilsStatic = mockStatic(Utils.class);
         MockedStatic<DimensionDisplayUtility> dimStatic = mockStatic(DimensionDisplayUtility.class)) {

      obContextStatic.when(OBContext::getOBContext).thenReturn(obContext);
      utilsStatic.when(() -> Utils.getJsonObject(any())).thenReturn(new JSONObject());

      SessionBuilder sessionBuilder = new SessionBuilder();
      JSONObject result = sessionBuilder.toJSON();

      JSONObject attributes = result.getJSONObject(ATTRIBUTES);
      assertEquals("N", attributes.getString(KEY_ACCT_CENTRALLY));
      assertTrue(!attributes.has(KEY_BP_APP_L));

      // The centralized configuration helper must not be invoked in decentralized mode.
      dimStatic.verify(() -> DimensionDisplayUtility.getAccountingDimensionConfiguration(client),
          org.mockito.Mockito.never());
    }
  }

  /**
   * Verifies that the session payload reports {@code passwordExpired=false} for a user whose
   * password is neither flagged as expired nor past the client's validity window.
   *
   * @throws JSONException if JSON operations fail during assertions or building
   */
  @Test
  void testToJSONReportsPasswordNotExpired() throws JSONException {
    try (MockedStatic<OBContext> obContextStatic = mockStatic(OBContext.class);
         MockedStatic<Utils> utilsStatic = mockStatic(Utils.class)) {

      obContextStatic.when(OBContext::getOBContext).thenReturn(obContext);
      utilsStatic.when(() -> Utils.getJsonObject(any())).thenReturn(new JSONObject());

      JSONObject result = new SessionBuilder().toJSON();

      assertTrue(result.has(PASSWORD_EXPIRED));
      assertFalse(result.getBoolean(PASSWORD_EXPIRED));
    }
  }

  /**
   * Verifies that the session payload reports {@code passwordExpired=true} when the administrator
   * flagged the user's password as expired, which is what drives the mandatory change screen.
   *
   * @throws JSONException if JSON operations fail during assertions or building
   */
  @Test
  void testToJSONReportsPasswordExpiredWhenUserFlagged() throws JSONException {
    when(user.isPasswordExpired()).thenReturn(true);

    try (MockedStatic<OBContext> obContextStatic = mockStatic(OBContext.class);
         MockedStatic<Utils> utilsStatic = mockStatic(Utils.class)) {

      obContextStatic.when(OBContext::getOBContext).thenReturn(obContext);
      utilsStatic.when(() -> Utils.getJsonObject(any())).thenReturn(new JSONObject());

      JSONObject result = new SessionBuilder().toJSON();

      assertTrue(result.getBoolean(PASSWORD_EXPIRED));
    }
  }

  /**
   * Verifies that the session payload reports the language the context resolved, which the client
   * needs to load the message dictionary when the user has no default language of their own.
   *
   * @throws JSONException if JSON operations fail during assertions or building
   */
  @Test
  void testToJSONReportsCurrentLanguage() throws JSONException {
    try (MockedStatic<OBContext> obContextStatic = mockStatic(OBContext.class);
         MockedStatic<Utils> utilsStatic = mockStatic(Utils.class)) {

      obContextStatic.when(OBContext::getOBContext).thenReturn(obContext);
      utilsStatic.when(() -> Utils.getJsonObject(any())).thenReturn(new JSONObject());

      JSONObject result = new SessionBuilder().toJSON();

      assertEquals(LANGUAGE_CODE, result.getString(CURRENT_LANGUAGE));
    }
  }

  /**
   * Verifies that a context without a language does not break the payload, so a missing language
   * degrades to the client fallback instead of failing the whole session request.
   *
   * @throws JSONException if JSON operations fail during assertions or building
   */
  @Test
  void testToJSONWithoutContextLanguage() throws JSONException {
    when(obContext.getLanguage()).thenReturn(null);

    try (MockedStatic<OBContext> obContextStatic = mockStatic(OBContext.class);
         MockedStatic<Utils> utilsStatic = mockStatic(Utils.class)) {

      obContextStatic.when(OBContext::getOBContext).thenReturn(obContext);
      utilsStatic.when(() -> Utils.getJsonObject(any())).thenReturn(new JSONObject());

      JSONObject result = new SessionBuilder().toJSON();

      assertNotNull(result);
      assertTrue(result.isNull(CURRENT_LANGUAGE));
    }
  }

  /**
   * Builds the session JSON with the context and the JSON utilities mocked, the arrangement the
   * multi-client warehouse tests share.
   *
   * @return the session JSON
   * @throws JSONException if building the JSON fails
   */
  private JSONObject buildSessionJson() throws JSONException {
    try (MockedStatic<OBContext> obContextStatic = mockStatic(OBContext.class);
         MockedStatic<Utils> utilsStatic = mockStatic(Utils.class)) {

      obContextStatic.when(OBContext::getOBContext).thenReturn(obContext);
      utilsStatic.when(() -> Utils.getJsonObject(any())).thenReturn(new JSONObject());

      return new SessionBuilder().toJSON();
    }
  }

  /**
   * Collects the warehouse ids of every organization of one role of the session JSON.
   *
   * @param sessionJson the session JSON
   * @param roleIndex position of the role in the {@code roles} array
   * @return the ids of the warehouses offered by any organization of the role
   * @throws JSONException if the JSON lacks the expected structure
   */
  private Set<String> warehouseIdsOfRole(JSONObject sessionJson, int roleIndex) throws JSONException {
    Set<String> ids = new HashSet<>();
    JSONArray orgs = sessionJson.getJSONArray(ROLES).getJSONObject(roleIndex).getJSONArray(ORGANIZATIONS);
    for (int j = 0; j < orgs.length(); j++) {
      JSONArray warehouses = orgs.getJSONObject(j).getJSONArray(WAREHOUSES);
      for (int k = 0; k < warehouses.length(); k++) {
        ids.add(warehouses.getJSONObject(k).getString("id"));
      }
    }
    return ids;
  }

  /**
   * Regression test (ETP-5832): a user with roles of several clients (e.g. a sample-data client
   * and the System client) gets the warehouses of each client queried with that client's own
   * organizations. Querying only the client of the first role left the other clients' roles
   * without their warehouses.
   *
   * @throws JSONException if JSON operations fail during building
   */
  @Test
  void testWarehousesAreFetchedPerClientOfEachRole() throws JSONException {
    buildSessionJson();

    verify(warehousesQuery).setParameter(CLIENT_ID_PARAM, CLIENT1_ID);
    verify(warehousesQuery).setParameter(CLIENT_ID_PARAM, CLIENT2_ID);
    verify(warehousesQuery).setParameter(ORG_IDS_PARAM, Collections.singleton(ORG1_ID));
    verify(warehousesQuery).setParameter(ORG_IDS_PARAM, Collections.singleton(ORG2_ID));
  }

  /**
   * Regression test (ETP-5832): a role is offered only the warehouses of its own client, even when
   * its organization tree overlaps another client's warehouse organization (as the {@code *}
   * organization contains every other one).
   *
   * @throws JSONException if JSON operations fail during assertions or building
   */
  @Test
  void testRoleNeverGetsTheWarehousesOfAnotherClient() throws JSONException {
    when(warehousesQuery.list()).thenReturn(List.of(warehouse1), List.of(warehouse2));
    when(osp.getChildTree(ORG2_ID, true)).thenReturn(Set.of(ORG1_ID, ORG2_ID));

    JSONObject sessionJson = buildSessionJson();

    assertEquals(Set.of(WAREHOUSE1_ID), warehouseIdsOfRole(sessionJson, 0));
    assertEquals(Set.of(WAREHOUSE2_ID), warehouseIdsOfRole(sessionJson, 1));
  }

  /**
   * Verifies that the roles of the same client share a single warehouse query with the
   * organizations of all of them, so the per-client fetch does not bring back one query per role.
   *
   * @throws JSONException if JSON operations fail during building
   */
  @Test
  void testRolesOfTheSameClientShareOneWarehouseQuery() throws JSONException {
    when(role2.getClient()).thenReturn(client1);

    buildSessionJson();

    verify(session, times(1)).createQuery(anyString(), eq(Warehouse.class));
    verify(warehousesQuery).setParameter(ORG_IDS_PARAM, Set.of(ORG1_ID, ORG2_ID));
  }

  /**
   * Test that SessionBuilder constructor works correctly.
   */
  @Test
  void testConstructorSuccessful() {
    try (MockedStatic<OBContext> obContextStatic = mockStatic(OBContext.class)) {
      obContextStatic.when(OBContext::getOBContext).thenReturn(obContext);

      assertDoesNotThrow(SessionBuilder::new);
    }
  }


  /**
   * Validates the structural integrity of the roles JSON, including role, organization, and warehouse fields.
   *
   * @throws JSONException if JSON operations fail during assertions or building
   */
  @Test
  void testRolesStructure() throws JSONException {
    try (MockedStatic<OBContext> obContextStatic = mockStatic(OBContext.class);
         MockedStatic<Utils> utilsStatic = mockStatic(Utils.class)) {

      obContextStatic.when(OBContext::getOBContext).thenReturn(obContext);
      utilsStatic.when(() -> Utils.getJsonObject(any())).thenReturn(new JSONObject());

      SessionBuilder sessionBuilder = new SessionBuilder();
      JSONObject result = sessionBuilder.toJSON();

      JSONArray roles = result.getJSONArray(ROLES);
      assertEquals(2, roles.length());

      for (int i = 0; i < roles.length(); i++) {
        JSONObject roleObj = roles.getJSONObject(i);
        assertTrue(roleObj.has("id"));
        assertTrue(roleObj.has("name"));
        assertTrue(roleObj.has(ORGANIZATIONS));
        assertTrue(roleObj.has("client"));

        JSONArray orgs = roleObj.getJSONArray(ORGANIZATIONS);
        for (int j = 0; j < orgs.length(); j++) {
          JSONObject orgObj = orgs.getJSONObject(j);
          assertTrue(orgObj.has("id"));
          assertTrue(orgObj.has("name"));
          assertTrue(orgObj.has(WAREHOUSES));

          JSONArray warehouses = orgObj.getJSONArray(WAREHOUSES);
          for (int k = 0; k < warehouses.length(); k++) {
            JSONObject warehouseObj = warehouses.getJSONObject(k);
            assertTrue(warehouseObj.has("id"));
            assertTrue(warehouseObj.has("name"));
          }
        }
      }
    }
  }

  /**
   * Makes the accounting schema element query return the given element types.
   *
   * @param elementTypes the active element types of the accounting schema
   */
  private void mockAcctSchemaElementTypes(List<String> elementTypes) {
    when(session.createQuery(anyString(), eq(String.class))).thenReturn(elementTypesQuery);
    when(elementTypesQuery.setParameter(anyString(), any())).thenReturn(elementTypesQuery);
    when(elementTypesQuery.list()).thenReturn(elementTypes);
  }

  /**
   * Builds the session with the given ledger (accounting schema) per organization id and
   * returns its {@code attributes}.
   *
   * @param ledgerByOrganization the accounting schema id of each organization that has one
   * @return the session attributes
   * @throws JSONException if JSON operations fail while building or reading the session
   */
  private JSONObject buildAttributesWithLedgers(Map<String, String> ledgerByOrganization) throws JSONException {
    try (MockedStatic<OBContext> obContextStatic = mockStatic(OBContext.class);
         MockedStatic<Utils> utilsStatic = mockStatic(Utils.class);
         MockedStatic<OBLedgerUtils> ledgerStatic = mockStatic(OBLedgerUtils.class)) {

      obContextStatic.when(OBContext::getOBContext).thenReturn(obContext);
      utilsStatic.when(() -> Utils.getJsonObject(any())).thenReturn(new JSONObject());
      ledgerStatic.when(() -> OBLedgerUtils.getOrgLedger(anyString()))
          .thenAnswer(invocation -> ledgerByOrganization.get(invocation.<String>getArgument(0)));

      return new SessionBuilder().toJSON().getJSONObject(ATTRIBUTES);
    }
  }

  /**
   * Verifies that the session carries the classic {@code $Element_<elementtype>="Y"} values for
   * the active elements of the current organization's accounting schema, as Classic login does.
   *
   * @throws JSONException if JSON operations fail during assertions or building
   */
  @Test
  void testToJSONIncludesClassicElementValuesOfTheOrganizationLedger() throws JSONException {
    mockAcctSchemaElementTypes(Arrays.asList(ELEMENT_ORGANIZATION, ELEMENT_BUSINESS_PARTNER));

    JSONObject attributes = buildAttributesWithLedgers(Map.of(ORG_ID, ACCT_SCHEMA_ID));

    assertEquals(YES, attributes.getString(KEY_ELEMENT_OO));
    assertEquals(YES, attributes.getString(KEY_ELEMENT_BP));
    assertEquals(NO, attributes.getString(KEY_ACCT_CENTRALLY));
    verify(elementTypesQuery).setParameter("schemaId", ACCT_SCHEMA_ID);
  }

  /**
   * Verifies that, when the current organization has no ledger, the classic values come from the
   * ledger of an organization of the role, as Classic login falls back to.
   *
   * @throws JSONException if JSON operations fail during assertions or building
   */
  @Test
  void testToJSONResolvesClassicElementValuesFromARoleOrganizationLedger() throws JSONException {
    mockAcctSchemaElementTypes(Collections.singletonList(ELEMENT_CAMPAIGN));

    JSONObject attributes = buildAttributesWithLedgers(Map.of(ORG1_ID, ACCT_SCHEMA_ID));

    assertEquals(YES, attributes.getString(KEY_ELEMENT_MC));
    verify(elementTypesQuery).setParameter("schemaId", ACCT_SCHEMA_ID);
  }

  /**
   * Verifies that no classic values are added when no organization has a ledger, and that the
   * accounting schema elements are not queried.
   *
   * @throws JSONException if JSON operations fail during assertions or building
   */
  @Test
  void testToJSONOmitsClassicElementValuesWithoutLedger() throws JSONException {
    JSONObject attributes = buildAttributesWithLedgers(Collections.emptyMap());

    assertFalse(attributes.has(KEY_ELEMENT_OO));
    assertEquals(NO, attributes.getString(KEY_ACCT_CENTRALLY));
    verify(session, never()).createQuery(anyString(), eq(String.class));
  }

  /**
   * Verifies that a failure loading the accounting schema elements only leaves the classic values
   * out: the session and its other attributes are still built.
   *
   * @throws JSONException if JSON operations fail during assertions or building
   */
  @Test
  void testToJSONKeepsTheSessionWhenAcctSchemaElementsFail() throws JSONException {
    mockAcctSchemaElementTypes(Collections.emptyList());
    when(elementTypesQuery.list()).thenThrow(new IllegalStateException(DATABASE_ERROR));

    JSONObject attributes = buildAttributesWithLedgers(Map.of(ORG_ID, ACCT_SCHEMA_ID));

    assertFalse(attributes.has(KEY_ELEMENT_OO));
    assertEquals(NO, attributes.getString(KEY_ACCT_CENTRALLY));
  }

  /**
   * The menu logo of the session client is answered with its image id and version, so the new UI shows it in
   * the sidebar and requests it again when the role (and so the client) changes.
   *
   * @throws JSONException if the session JSON cannot be read
   */
  @Test
  void testToJSONDescribesTheClientMenuLogo() throws JSONException {
    Image menuImage = mock(Image.class);
    when(menuImage.getId()).thenReturn(IMAGE_ID);
    when(menuImage.getUpdated()).thenReturn(new Date(IMAGE_VERSION));
    ClientInformation clientInformation = mock(ClientInformation.class);
    when(clientInformation.getYourCompanyMenuImage()).thenReturn(menuImage);
    when(obDal.get(ClientInformation.class, CLIENT_ID)).thenReturn(clientInformation);

    JSONObject companyLogo = buildSessionJson().getJSONObject(SessionBuilder.COMPANY_LOGO);

    assertEquals(IMAGE_ID, companyLogo.getString(BrandingLogos.ID));
    assertEquals(IMAGE_VERSION, companyLogo.getLong(BrandingLogos.VERSION));
  }

  /**
   * Without a menu logo in Client Info nor in System Info the session answers none, and the new UI shows the
   * Etendo logo.
   *
   * @throws JSONException if building the session JSON fails
   */
  @Test
  void testToJSONHasNoMenuLogoWhenNoneIsConfigured() throws JSONException {
    assertTrue(buildSessionJson().isNull(SessionBuilder.COMPANY_LOGO));
  }
}
