package com.divudi.ws.lims;

import javax.ws.rs.core.Response;
import javax.ws.rs.ext.RuntimeDelegate;

/**
 * The smallest JAX-RS runtime that the result receiving code needs in a unit
 * test: a response with a status and an entity. The test classpath has no
 * JAX-RS implementation.
 */
final class FakeJaxRs {

    private FakeJaxRs() {
    }

    static void install() {
        RuntimeDelegate.setInstance(new FakeRuntime());
    }

    private static UnsupportedOperationException unsupported() {
        return new UnsupportedOperationException("not needed in a unit test");
    }

    private static class FakeRuntime extends RuntimeDelegate {

        @Override
        public javax.ws.rs.core.UriBuilder createUriBuilder() {
            throw unsupported();
        }

        @Override
        public Response.ResponseBuilder createResponseBuilder() {
            return new FakeBuilder();
        }

        @Override
        public javax.ws.rs.core.Variant.VariantListBuilder createVariantListBuilder() {
            throw unsupported();
        }

        @Override
        public <T> T createEndpoint(javax.ws.rs.core.Application application, Class<T> endpointType) {
            throw unsupported();
        }

        @Override
        public <T> HeaderDelegate<T> createHeaderDelegate(Class<T> type) {
            throw unsupported();
        }

        @Override
        public javax.ws.rs.core.Link.Builder createLinkBuilder() {
            throw unsupported();
        }
    }

    private static class FakeBuilder extends Response.ResponseBuilder {

        private int status = 200;
        private Object entity;

        @Override
        public Response build() {
            return new FakeResponse(status, entity);
        }

        @Override
        public Response.ResponseBuilder clone() {
            FakeBuilder b = new FakeBuilder();
            b.status = status;
            b.entity = entity;
            return b;
        }

        @Override
        public Response.ResponseBuilder status(int status) {
            this.status = status;
            return this;
        }

        @Override
        public Response.ResponseBuilder status(int status, String reasonPhrase) {
            this.status = status;
            return this;
        }

        @Override
        public Response.ResponseBuilder entity(Object entity) {
            this.entity = entity;
            return this;
        }

        @Override
        public Response.ResponseBuilder entity(Object entity, java.lang.annotation.Annotation[] annotations) {
            this.entity = entity;
            return this;
        }

        @Override
        public Response.ResponseBuilder allow(String... methods) {
            throw unsupported();
        }

        @Override
        public Response.ResponseBuilder allow(java.util.Set<String> methods) {
            throw unsupported();
        }

        @Override
        public Response.ResponseBuilder cacheControl(javax.ws.rs.core.CacheControl c) {
            throw unsupported();
        }

        @Override
        public Response.ResponseBuilder encoding(String e) {
            throw unsupported();
        }

        @Override
        public Response.ResponseBuilder header(String n, Object v) {
            throw unsupported();
        }

        @Override
        public Response.ResponseBuilder replaceAll(javax.ws.rs.core.MultivaluedMap<String, Object> h) {
            throw unsupported();
        }

        @Override
        public Response.ResponseBuilder language(String l) {
            throw unsupported();
        }

        @Override
        public Response.ResponseBuilder language(java.util.Locale l) {
            throw unsupported();
        }

        @Override
        public Response.ResponseBuilder type(javax.ws.rs.core.MediaType t) {
            throw unsupported();
        }

        @Override
        public Response.ResponseBuilder type(String t) {
            throw unsupported();
        }

        @Override
        public Response.ResponseBuilder variant(javax.ws.rs.core.Variant v) {
            throw unsupported();
        }

        @Override
        public Response.ResponseBuilder contentLocation(java.net.URI u) {
            throw unsupported();
        }

        @Override
        public Response.ResponseBuilder cookie(javax.ws.rs.core.NewCookie... c) {
            throw unsupported();
        }

        @Override
        public Response.ResponseBuilder expires(java.util.Date d) {
            throw unsupported();
        }

        @Override
        public Response.ResponseBuilder lastModified(java.util.Date d) {
            throw unsupported();
        }

        @Override
        public Response.ResponseBuilder location(java.net.URI u) {
            throw unsupported();
        }

        @Override
        public Response.ResponseBuilder tag(javax.ws.rs.core.EntityTag t) {
            throw unsupported();
        }

        @Override
        public Response.ResponseBuilder tag(String t) {
            throw unsupported();
        }

        @Override
        public Response.ResponseBuilder variants(javax.ws.rs.core.Variant... v) {
            throw unsupported();
        }

        @Override
        public Response.ResponseBuilder variants(java.util.List<javax.ws.rs.core.Variant> v) {
            throw unsupported();
        }

        @Override
        public Response.ResponseBuilder links(javax.ws.rs.core.Link... l) {
            throw unsupported();
        }

        @Override
        public Response.ResponseBuilder link(java.net.URI u, String r) {
            throw unsupported();
        }

        @Override
        public Response.ResponseBuilder link(String u, String r) {
            throw unsupported();
        }
    }

    private static class FakeResponse extends Response {

        private final int status;
        private final Object entity;

        FakeResponse(int status, Object entity) {
            this.status = status;
            this.entity = entity;
        }

        @Override
        public int getStatus() {
            return status;
        }

        @Override
        public Object getEntity() {
            return entity;
        }

        @Override
        public boolean hasEntity() {
            return entity != null;
        }

        @Override
        public javax.ws.rs.core.Response.StatusType getStatusInfo() {
            throw unsupported();
        }

        @Override
        public <T> T readEntity(Class<T> type) {
            throw unsupported();
        }

        @Override
        public <T> T readEntity(javax.ws.rs.core.GenericType<T> type) {
            throw unsupported();
        }

        @Override
        public <T> T readEntity(Class<T> type, java.lang.annotation.Annotation[] a) {
            throw unsupported();
        }

        @Override
        public <T> T readEntity(javax.ws.rs.core.GenericType<T> type, java.lang.annotation.Annotation[] a) {
            throw unsupported();
        }

        @Override
        public boolean bufferEntity() {
            throw unsupported();
        }

        @Override
        public void close() {
            throw unsupported();
        }

        @Override
        public javax.ws.rs.core.MediaType getMediaType() {
            throw unsupported();
        }

        @Override
        public java.util.Locale getLanguage() {
            throw unsupported();
        }

        @Override
        public int getLength() {
            throw unsupported();
        }

        @Override
        public java.util.Set<String> getAllowedMethods() {
            throw unsupported();
        }

        @Override
        public java.util.Map<String, javax.ws.rs.core.NewCookie> getCookies() {
            throw unsupported();
        }

        @Override
        public javax.ws.rs.core.EntityTag getEntityTag() {
            throw unsupported();
        }

        @Override
        public java.util.Date getDate() {
            throw unsupported();
        }

        @Override
        public java.util.Date getLastModified() {
            throw unsupported();
        }

        @Override
        public java.net.URI getLocation() {
            throw unsupported();
        }

        @Override
        public java.util.Set<javax.ws.rs.core.Link> getLinks() {
            throw unsupported();
        }

        @Override
        public boolean hasLink(String relation) {
            throw unsupported();
        }

        @Override
        public javax.ws.rs.core.Link getLink(String relation) {
            throw unsupported();
        }

        @Override
        public javax.ws.rs.core.Link.Builder getLinkBuilder(String relation) {
            throw unsupported();
        }

        @Override
        public javax.ws.rs.core.MultivaluedMap<String, Object> getMetadata() {
            throw unsupported();
        }

        @Override
        public javax.ws.rs.core.MultivaluedMap<String, String> getStringHeaders() {
            throw unsupported();
        }

        @Override
        public String getHeaderString(String name) {
            throw unsupported();
        }
    }
}
