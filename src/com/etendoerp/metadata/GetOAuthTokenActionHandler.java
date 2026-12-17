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
package com.etendoerp.metadata;

import java.util.Map;

import javax.enterprise.context.ApplicationScoped;
import javax.servlet.ServletException;

import org.apache.commons.lang3.StringUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codehaus.jettison.json.JSONException;
import org.codehaus.jettison.json.JSONObject;
import org.hibernate.criterion.Restrictions;
import org.openbravo.base.exception.OBException;
import org.openbravo.client.kernel.BaseActionHandler;
import org.openbravo.dal.core.OBContext;
import org.openbravo.dal.service.OBDal;
import org.openbravo.erpCommon.utility.SystemInfo;

import com.etendoerp.etendorx.data.ETRXTokenInfo;
import com.etendoerp.etendorx.utils.GoogleServiceUtil;

/**
 * Answers the Google Drive access token of the current user, so the new UI can open the Google picker of the
 * ApproveGoogleDoc process.
 * <p>
 * The classic UI reads it from the {@code GetOAuthToken} servlet of {@code com.etendoerp.etendorx}. The new UI
 * reaches the backend through the kernel action handlers, which carry its session, and a plain servlet is not one of
 * them. The answer is the servlet's: {@code {"accessToken": "<token>"}}, or
 * {@code {"error": "Failed to retrieve token"}} when the user has no token or it cannot be refreshed.
 */
@ApplicationScoped
public class GetOAuthTokenActionHandler extends BaseActionHandler {

  private static final Logger log = LogManager.getLogger();

  /** Key of the access token in the answer. */
  static final String ACCESS_TOKEN = "accessToken";
  /** Key of the error in the answer. */
  static final String ERROR = "error";
  /** Error answered when the token cannot be read, the same as the servlet's. */
  static final String TOKEN_ERROR = "Failed to retrieve token";
  /** Provider of the tokens with a Google Drive scope, as the servlet looks them up. */
  private static final String GOOGLE_DRIVE_PROVIDER = "google%drive.%";

  /**
   * Reads the access token of the current user.
   *
   * @param parameters the request parameters (not used)
   * @param content    the request body (not used)
   * @return the access token, or the error
   */
  @Override
  protected JSONObject execute(Map<String, Object> parameters, String content) {
    try {
      return readToken();
    } catch (JSONException e) {
      throw new OBException(e);
    }
  }

  /**
   * Builds the answer with the access token of the current user, refreshing it when it is no longer valid.
   *
   * @return the access token, or the error when there is none or it cannot be refreshed
   * @throws JSONException if the answer cannot be built
   */
  private static JSONObject readToken() throws JSONException {
    JSONObject result = new JSONObject();
    try {
      ETRXTokenInfo token = findToken();
      if (token != null) {
        result.put(ACCESS_TOKEN, GoogleServiceUtil.getValidAccessTokenOrRefresh(token, getAccountId()).getToken());
        return result;
      }
      log.error("The user has no Google Drive token");
    } catch (RuntimeException | ServletException e) {
      log.error("Error retrieving the Google Drive token", e);
    }
    result.put(ERROR, TOKEN_ERROR);
    return result;
  }

  /**
   * Finds the Google Drive token of the current user.
   *
   * @return the token, or null when the user has none
   */
  private static ETRXTokenInfo findToken() {
    return (ETRXTokenInfo) OBDal.getInstance()
        .createCriteria(ETRXTokenInfo.class)
        .add(Restrictions.like(ETRXTokenInfo.PROPERTY_MIDDLEWAREPROVIDER, GOOGLE_DRIVE_PROVIDER))
        .add(Restrictions.eq(ETRXTokenInfo.PROPERTY_USER, OBContext.getOBContext().getUser()))
        .setMaxResults(1)
        .uniqueResult();
  }

  /**
   * Reads the system identifier, which the middleware expects as the account id.
   *
   * @return the system identifier, blank when the instance has none
   * @throws ServletException if it cannot be read
   */
  private static String getAccountId() throws ServletException {
    String accountId = SystemInfo.getSystemIdentifier();
    if (StringUtils.isBlank(accountId)) {
      log.warn("Empty system identifier, the account id sent to the middleware will be empty");
    }
    return accountId;
  }
}
