/*
 * Copyright 2024 Quest Software, Inc.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.quest.keycloak.protocol.wsfed.admin;

import com.quest.keycloak.protocol.wsfed.WSFedLoginProtocol;
import jakarta.ws.rs.*;
import jakarta.ws.rs.core.*;
import org.jboss.logging.Logger;
import org.keycloak.common.util.PemUtils;
import org.keycloak.crypto.Algorithm;
import org.keycloak.crypto.KeyUse;
import org.keycloak.crypto.KeyWrapper;
import org.keycloak.models.ClientModel;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.KeyManager;
import org.keycloak.models.RealmModel;
import org.keycloak.services.resources.RealmsResource;

import java.io.InputStream;
import java.net.URI;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * REST resource for WS-Federation client administration.
 * Provides an embedded UI and API for configuring WS-Fed specific client settings.
 *
 * Access URL: /realms/{realm}/protocol/wsfed/admin
 */
public class WSFedAdminResource {
    private static final Logger logger = Logger.getLogger(WSFedAdminResource.class);

    private final KeycloakSession session;
    private final RealmModel realm;

    public WSFedAdminResource(KeycloakSession session, RealmModel realm) {
        this.session = session;
        this.realm = realm;
    }

    /**
     * Serves the embedded WS-Fed admin HTML page.
     */
    @GET
    @Produces(MediaType.TEXT_HTML)
    public Response getAdminPage() {
        InputStream html = getClass().getResourceAsStream("/wsfed-admin.html");
        if (html == null) {
            return Response.status(Response.Status.NOT_FOUND)
                    .entity("Admin page not found")
                    .build();
        }
        return Response.ok(html)
                .header("Content-Type", "text/html; charset=UTF-8")
                .build();
    }

    /**
     * Returns a list of WS-Fed clients in the realm.
     */
    @GET
    @Path("/clients")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getWsFedClients() {
        List<Map<String, String>> clients = session.clients().getClientsStream(realm)
                .filter(client -> WSFedLoginProtocol.LOGIN_PROTOCOL.equals(client.getProtocol()))
                .map(client -> {
                    Map<String, String> clientInfo = new HashMap<>();
                    clientInfo.put("id", client.getId());
                    clientInfo.put("clientId", client.getClientId());
                    clientInfo.put("name", client.getName() != null ? client.getName() : "");
                    return clientInfo;
                })
                .collect(Collectors.toList());
        return Response.ok(clients).build();
    }

    /**
     * Returns WS-Fed specific settings for a client.
     */
    @GET
    @Path("/clients/{clientId}/settings")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getClientSettings(@PathParam("clientId") String clientId) {
        ClientModel client = realm.getClientById(clientId);
        if (client == null) {
            return Response.status(Response.Status.NOT_FOUND)
                    .entity(Map.of("error", "Client not found"))
                    .build();
        }

        if (!WSFedLoginProtocol.LOGIN_PROTOCOL.equals(client.getProtocol())) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity(Map.of("error", "Client is not a WS-Federation client"))
                    .build();
        }

        Map<String, Object> settings = new HashMap<>();
        settings.put("id", client.getId());
        settings.put("clientId", client.getClientId());
        settings.put("name", client.getName());

        // WS-Fed specific attributes
        settings.put(WSFedLoginProtocol.WSFED_SAML_ASSERTION_TOKEN_FORMAT,
                getAttributeOrDefault(client, WSFedLoginProtocol.WSFED_SAML_ASSERTION_TOKEN_FORMAT, "SAML 2.0"));
        settings.put(WSFedLoginProtocol.WSFED_JWT,
                getAttributeOrDefault(client, WSFedLoginProtocol.WSFED_JWT, "false"));
        settings.put(WSFedLoginProtocol.WSFED_X5T,
                getAttributeOrDefault(client, WSFedLoginProtocol.WSFED_X5T, "false"));
        settings.put("saml.encrypt",
                getAttributeOrDefault(client, "saml.encrypt", "false"));

        return Response.ok(settings).build();
    }

    /**
     * Updates WS-Fed specific settings for a client.
     */
    @PUT
    @Path("/clients/{clientId}/settings")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    public Response saveClientSettings(@PathParam("clientId") String clientId, Map<String, String> settings) {
        ClientModel client = realm.getClientById(clientId);
        if (client == null) {
            return Response.status(Response.Status.NOT_FOUND)
                    .entity(Map.of("error", "Client not found"))
                    .build();
        }

        if (!WSFedLoginProtocol.LOGIN_PROTOCOL.equals(client.getProtocol())) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity(Map.of("error", "Client is not a WS-Federation client"))
                    .build();
        }

        // Update WS-Fed specific attributes
        if (settings.containsKey(WSFedLoginProtocol.WSFED_SAML_ASSERTION_TOKEN_FORMAT)) {
            client.setAttribute(WSFedLoginProtocol.WSFED_SAML_ASSERTION_TOKEN_FORMAT,
                    settings.get(WSFedLoginProtocol.WSFED_SAML_ASSERTION_TOKEN_FORMAT));
        }
        if (settings.containsKey(WSFedLoginProtocol.WSFED_JWT)) {
            client.setAttribute(WSFedLoginProtocol.WSFED_JWT,
                    settings.get(WSFedLoginProtocol.WSFED_JWT));
        }
        if (settings.containsKey(WSFedLoginProtocol.WSFED_X5T)) {
            client.setAttribute(WSFedLoginProtocol.WSFED_X5T,
                    settings.get(WSFedLoginProtocol.WSFED_X5T));
        }
        if (settings.containsKey("saml.encrypt")) {
            client.setAttribute("saml.encrypt", settings.get("saml.encrypt"));
        }

        logger.infof("Updated WS-Fed settings for client %s in realm %s", client.getClientId(), realm.getName());

        return Response.ok(Map.of("success", true, "message", "Settings saved successfully")).build();
    }

    /**
     * Returns information about the current realm for the admin page.
     */
    @GET
    @Path("/realm-info")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getRealmInfo() {
        Map<String, String> info = new HashMap<>();
        info.put("realm", realm.getName());
        info.put("displayName", realm.getDisplayName() != null ? realm.getDisplayName() : realm.getName());
        return Response.ok(info).build();
    }

    /**
     * Returns WS-Fed metadata including the signing certificate for SharePoint/ADFS configuration.
     */
    @GET
    @Path("/metadata")
    @Produces(MediaType.APPLICATION_JSON)
    public Response getMetadata() {
        try {
            URI baseUri = session.getContext().getUri().getBaseUri();

            // Get the active signing key
            KeyManager keyManager = session.keys();
            KeyWrapper activeKey = keyManager.getActiveKey(realm, KeyUse.SIG, Algorithm.RS256);

            if (activeKey == null || activeKey.getCertificate() == null) {
                return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                        .entity(Map.of("error", "No active signing certificate found for realm"))
                        .build();
            }

            // Get the certificate in PEM format (without headers for certif.cer file)
            String certificatePem = PemUtils.encodeCertificate(activeKey.getCertificate());

            // Build URLs
            String realmUrl = RealmsResource.realmBaseUrl(UriBuilder.fromUri(baseUri))
                    .build(realm.getName()).toString();
            String protocolUrl = RealmsResource.protocolUrl(UriBuilder.fromUri(baseUri))
                    .build(realm.getName(), WSFedLoginProtocol.LOGIN_PROTOCOL).toString();
            String metadataUrl = protocolUrl + "/descriptor";

            Map<String, String> metadata = new HashMap<>();
            metadata.put("entityId", realmUrl);
            metadata.put("stsEndpoint", protocolUrl);
            metadata.put("metadataUrl", metadataUrl);
            metadata.put("x509Certificate", certificatePem);

            return Response.ok(metadata).build();
        } catch (Exception e) {
            logger.error("Error retrieving WS-Fed metadata", e);
            return Response.status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity(Map.of("error", "Failed to retrieve metadata: " + e.getMessage()))
                    .build();
        }
    }

    private String getAttributeOrDefault(ClientModel client, String attribute, String defaultValue) {
        String value = client.getAttribute(attribute);
        return value != null ? value : defaultValue;
    }
}
