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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.MockedStatic;
import org.openbravo.client.application.ApplicationConstants;
import org.openbravo.client.application.GCSystem;
import org.openbravo.client.application.GCTab;
import org.openbravo.client.application.window.StandardWindowComponent;
import org.openbravo.dal.core.OBContext;
import org.openbravo.dal.service.OBCriteria;
import org.openbravo.dal.service.OBDal;
import org.openbravo.model.ad.datamodel.Table;
import org.openbravo.model.ad.ui.Tab;

/**
 * Unit tests for {@link TabGridSummary}, which mirrors Classic {@code OBViewGridComponent.getAllowSummaryFunctions}.
 */
class TabGridSummaryTest {

  private static final String TAB_CONFIG_DEFAULT = "D";

  private MockedStatic<OBContext> obContextStatic;
  private MockedStatic<OBDal> obDalStatic;
  private MockedStatic<StandardWindowComponent> windowComponentStatic;
  private OBCriteria<GCTab> tabConfigCriteria;

  /**
   * Mocks the DAL access the resolver uses: admin mode, the tab grid configuration query and the system grid
   * configuration. By default there is no grid configuration at all.
   */
  @BeforeEach
  @SuppressWarnings("unchecked")
  void setUp() {
    obContextStatic = mockStatic(OBContext.class);
    obDalStatic = mockStatic(OBDal.class);
    windowComponentStatic = mockStatic(StandardWindowComponent.class);

    OBDal dal = mock(OBDal.class);
    tabConfigCriteria = mock(OBCriteria.class);
    obDalStatic.when(OBDal::getInstance).thenReturn(dal);
    when(dal.createCriteria(GCTab.class)).thenReturn(tabConfigCriteria);
    when(tabConfigCriteria.add(any())).thenReturn(tabConfigCriteria);
    when(tabConfigCriteria.addOrder(any())).thenReturn(tabConfigCriteria);
    when(tabConfigCriteria.setMaxResults(1)).thenReturn(tabConfigCriteria);
    givenTabConfig(null);
    givenSystemConfig(null);
  }

  /** Releases the static mocks. */
  @AfterEach
  void tearDown() {
    windowComponentStatic.close();
    obDalStatic.close();
    obContextStatic.close();
  }

  /**
   * A tab whose table is HQL or datasource based never allows summaries, without reading any grid configuration.
   *
   * @param dataOriginType the data origin of the tab's table
   */
  @ParameterizedTest
  @ValueSource(strings = { ApplicationConstants.HQLBASEDTABLE, ApplicationConstants.DATASOURCEBASEDTABLE })
  void queryBasedTablesNeverAllowSummaries(String dataOriginType) {
    givenTabConfig(TabGridSummary.TAB_CONFIG_YES);

    assertFalse(TabGridSummary.resolve(tabOf(dataOriginType)));
    verify(tabConfigCriteria, never()).uniqueResult();
  }

  /**
   * The tab grid configuration decides when it says yes or no, whatever the system configuration says.
   *
   * @param tabConfig the tab setting
   * @param systemAllows the system setting
   * @param expected the expected flag
   */
  @ParameterizedTest
  @MethodSource("tabConfigCases")
  void tabConfigDecidesWhenExplicit(String tabConfig, boolean systemAllows, boolean expected) {
    givenTabConfig(tabConfig);
    givenSystemConfig(systemAllows);

    assertEquals(expected, TabGridSummary.resolve(tableBasedTab()));
  }

  /**
   * Cases of {@link #tabConfigDecidesWhenExplicit}.
   *
   * @return tab setting, system setting and expected flag
   */
  static Stream<Arguments> tabConfigCases() {
    return Stream.of(
        Arguments.of(TabGridSummary.TAB_CONFIG_YES, false, true),
        Arguments.of(TabGridSummary.TAB_CONFIG_NO, true, false),
        Arguments.of(TAB_CONFIG_DEFAULT, false, false),
        Arguments.of(TAB_CONFIG_DEFAULT, true, true),
        Arguments.of(null, false, false));
  }

  /** Without any grid configuration, summaries are allowed, as in Classic. */
  @Test
  void allowsSummariesWithoutGridConfiguration() {
    assertEquals(true, TabGridSummary.resolve(tableBasedTab()));
  }

  /** A system configuration without a value for the flag keeps the Classic default (allowed). */
  @Test
  void systemConfigWithoutValueAllowsSummaries() {
    GCSystem systemConfig = mock(GCSystem.class);
    when(systemConfig.isAllowSummaryFunctions()).thenReturn(null);
    windowComponentStatic.when(StandardWindowComponent::getSystemGridConfig).thenReturn(Optional.of(systemConfig));

    assertEquals(true, TabGridSummary.getSystemConfigValue());
  }

  /** The table origin check: only HQL and datasource tables are query based. */
  @Test
  void onlyHqlAndDatasourceTablesAreQueryBased() {
    assertFalse(TabGridSummary.isQueryBasedTable(tabOf(ApplicationConstants.TABLEBASEDTABLE).getTable()));
  }

  private void givenTabConfig(String value) {
    GCTab tabConfig = null;
    if (value != null) {
      tabConfig = mock(GCTab.class);
      when(tabConfig.getAllowSummaryFunctions()).thenReturn(value);
    }
    when(tabConfigCriteria.uniqueResult()).thenReturn(tabConfig);
  }

  private void givenSystemConfig(Boolean allows) {
    Optional<GCSystem> systemConfig = Optional.empty();
    if (allows != null) {
      GCSystem config = mock(GCSystem.class);
      when(config.isAllowSummaryFunctions()).thenReturn(allows);
      systemConfig = Optional.of(config);
    }
    Optional<GCSystem> result = systemConfig;
    windowComponentStatic.when(StandardWindowComponent::getSystemGridConfig).thenReturn(result);
  }

  private static Tab tableBasedTab() {
    return tabOf(ApplicationConstants.TABLEBASEDTABLE);
  }

  private static Tab tabOf(String dataOriginType) {
    Table table = mock(Table.class);
    when(table.getDataOriginType()).thenReturn(dataOriginType);
    Tab tab = mock(Tab.class);
    when(tab.getTable()).thenReturn(table);
    return tab;
  }
}
