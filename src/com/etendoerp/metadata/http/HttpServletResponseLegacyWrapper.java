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

package com.etendoerp.metadata.http;

 import jakarta.servlet.ServletOutputStream;
 import jakarta.servlet.WriteListener;
 import jakarta.servlet.http.HttpServletResponse;
 import java.io.ByteArrayOutputStream;
 import java.io.IOException;
 import java.io.OutputStreamWriter;
 import java.io.PrintWriter;
 import java.io.UnsupportedEncodingException;
 import java.nio.charset.StandardCharsets;

 /**
  * A custom HttpServletResponseLegacyWrapper that captures the output written to the response.
  * It allows retrieval of the captured output as a byte array or string.
  */
 public class HttpServletResponseLegacyWrapper extends jakarta.servlet.http.HttpServletResponseWrapper {

   static final String CONTENT_DISPOSITION_HEADER = "Content-Disposition";
   private static final String ATTACHMENT_DISPOSITION = "attachment";
   private static final String HTML_CONTENT_TYPE = "text/html";

   // Buffer to capture response content.
   private final ByteArrayOutputStream contentCapture;
   private CapturingServletOutputStream capturingStream;
   private PrintWriter writer;
   private boolean outputStreamUsed = false;
   private boolean writerUsed = false;
   private String redirectLocation = null;
   private boolean redirected = false;
   // Encoding resolved on first read/write and reused for the lifetime of the
   // wrapper, so encoding changes mid-flight don't corrupt the captured bytes.
   private String capturedEncoding;
   // Content-Type and Content-Disposition declared by the included legacy servlet.
   // The container ignores headers set inside a RequestDispatcher.include(), so they
   // are recorded here to detect and replay file responses (e.g. bank files).
   private String capturedContentType;
   private String capturedContentDisposition;

   /**
    * Constructs a new HttpServletResponseLegacyWrapper.
    *
    * @param response The original HttpServletResponse.
    */
   public HttpServletResponseLegacyWrapper(HttpServletResponse response) {
     super(response);
     int bufferSize = response.getBufferSize() > 0 ? response.getBufferSize() : 1024;
     this.contentCapture = new ByteArrayOutputStream(bufferSize);
   }

   /**
    * Returns a ServletOutputStream which writes to an internal buffer.
    *
    * @return A ServletOutputStream for writing binary data.
    * @throws IOException If an I/O error occurs.
    * @throws IllegalStateException If getWriter() has already been called.
    */
   @Override
   public ServletOutputStream getOutputStream() throws IOException {
     if (writerUsed) {
       throw new IllegalStateException("getWriter() has already been called for this response");
     }
     if (capturingStream == null) {
       resolveCapturedEncoding();
       capturingStream = new CapturingServletOutputStream(contentCapture);
     }
     outputStreamUsed = true;
     return capturingStream;
   }

   /**
    * Sends a temporary redirect response to the client using the specified redirect location URL.
    * This implementation captures the redirect location without actually sending the redirect to the client.
    *
    * @param location The redirect location URL.
    * @throws IOException If an I/O error occurs.
    */
   @Override
   public void sendRedirect(String location) throws IOException {
     this.redirectLocation = location;
     this.redirected = true;
   }

   // Absorbed: script injection changes the body size, so the real
   // Content-Length must be recomputed by the container from the final bytes.
   // The other headers/status/content-type can still pass through to the
   // underlying response via the base wrapper.

   @Override
   public void setContentLength(int len) {
     // no-op
   }

   @Override
   public void setContentLengthLong(long len) {
     // no-op
   }

   /**
    * Records the Content-Type declared by the included servlet and delegates to the wrapped response.
    *
    * @param type the declared content type
    */
   @Override
   public void setContentType(String type) {
     capturedContentType = type;
     super.setContentType(type);
   }

   /**
    * Records the Content-Disposition header (case-insensitive) and delegates to the wrapped response.
    *
    * @param name  the header name
    * @param value the header value
    */
   @Override
   public void setHeader(String name, String value) {
     captureContentDisposition(name, value);
     super.setHeader(name, value);
   }

   /**
    * Records the Content-Disposition header (case-insensitive) and delegates to the wrapped response.
    *
    * @param name  the header name
    * @param value the header value
    */
   @Override
   public void addHeader(String name, String value) {
     captureContentDisposition(name, value);
     super.addHeader(name, value);
   }

   private void captureContentDisposition(String name, String value) {
     if (CONTENT_DISPOSITION_HEADER.equalsIgnoreCase(name)) {
       capturedContentDisposition = value;
     }
   }

   /**
    * Returns the Content-Type declared by the included servlet.
    *
    * @return the declared content type, or {@code null} when none was set
    */
   public String getCapturedContentType() {
     return capturedContentType;
   }

   /**
    * Returns the Content-Disposition header declared by the included servlet.
    *
    * @return the declared content disposition, or {@code null} when none was set
    */
   public String getCapturedContentDisposition() {
     return capturedContentDisposition;
   }

   /**
    * Tells whether the included servlet answered with a file instead of a page: its
    * Content-Disposition is an attachment, or it declares a disposition for a non-HTML
    * content type (e.g. {@code inline; filename=...} with {@code application/txt}).
    * Responses without a Content-Disposition (pages, AJAX, JSON, XML) are never files.
    *
    * @return {@code true} when the captured output must be delivered as a download
    */
   public boolean isFileResponse() {
     if (capturedContentDisposition == null) {
       return false;
     }
     if (capturedContentDisposition.trim().toLowerCase().startsWith(ATTACHMENT_DISPOSITION)) {
       return true;
     }
     return capturedContentType == null || !capturedContentType.toLowerCase().contains(HTML_CONTENT_TYPE);
   }

   /**
    * Indicates whether a redirect has been sent for this response.
    *
    * @return true if sendRedirect() has been called, false otherwise.
    */
   public boolean isRedirected() {
     return redirected;
   }

   /**
    * Returns the redirect location URL that was set by sendRedirect().
    *
    * @return The redirect location URL, or null if no redirect has been set.
    */
   public String getRedirectLocation() {
     return redirectLocation;
   }

   /**
    * Returns a PrintWriter that writes to an internal buffer.
    *
    * @return A PrintWriter for writing character data.
    * @throws IOException If an I/O error occurs.
    * @throws IllegalStateException If getOutputStream() has already been called.
    */
   @Override
   public PrintWriter getWriter() throws IOException {
     if (outputStreamUsed) {
       throw new IllegalStateException("getOutputStream() has already been called for this response");
     }
     if (writer == null) {
       writer = new PrintWriter(new OutputStreamWriter(contentCapture, resolveCapturedEncoding()));
     }
     writerUsed = true;
     return writer;
   }

   /**
    * Resolves the character encoding to use for this captured response, lazily
    * and only once. Subsequent calls return the cached value so writes and
    * reads always agree, even if the underlying response's encoding changes
    * mid-flight via {@code setContentType()}/{@code setCharacterEncoding()}
    * during the {@code RequestDispatcher.include()} chain. Falls back to UTF-8
    * when the underlying response has no encoding set.
    *
    * @return the cached encoding name, never null.
    */
   private String resolveCapturedEncoding() {
     if (capturedEncoding == null) {
       String encoding = getCharacterEncoding();
       capturedEncoding = (encoding != null) ? encoding : StandardCharsets.UTF_8.name();
     }
     return capturedEncoding;
   }

   /**
    * Retrieves the captured response content as a byte array.
    *
    * @return The captured content in bytes.
    */
   public byte[] getCapturedOutput() {
     try {
       if (writer != null) {
         writer.flush();
       } else if (capturingStream != null) {
         capturingStream.flush();
       }
     } catch (IOException e) {
       // Flush exceptions are ignored.
     }
     return contentCapture.toByteArray();
   }

   /**
    * Retrieves the captured response content as a String.
    *
    * @return The captured content as a String.
    * @throws UnsupportedEncodingException If the character encoding is not supported.
    */
   public String getCapturedOutputAsString() throws UnsupportedEncodingException {
     byte[] bytes = getCapturedOutput();
     return new String(bytes, resolveCapturedEncoding());
   }

   /**
    * Flush the buffers of the writer or output stream.
    *
    * @throws IOException If an I/O error occurs.
    */
   @Override
   public void flushBuffer() throws IOException {
     if (writer != null) {
       writer.flush();
     } else if (capturingStream != null) {
       capturingStream.flush();
     }
   }

   /**
    * Resets the response buffer and the captured content.
    */
   @Override
   public void resetBuffer() {
     super.resetBuffer();
     contentCapture.reset();
   }

   /**
    * Resets the entire response state including headers, status, and captured content.
    */
   @Override
   public void reset() {
     super.reset();
     contentCapture.reset();
     outputStreamUsed = false;
     writerUsed = false;
     writer = null;
     capturingStream = null;
     capturedEncoding = null;
     capturedContentType = null;
     capturedContentDisposition = null;
   }

   /**
    * A custom implementation of ServletOutputStream that writes to a ByteArrayOutputStream.
    */
   private static class CapturingServletOutputStream extends ServletOutputStream {

     // Underlying buffer to capture output.
     private final ByteArrayOutputStream buffer;

     /**
      * Constructs a new CapturingServletOutputStream.
      *
      * @param buffer The ByteArrayOutputStream to capture output.
      */
     public CapturingServletOutputStream(ByteArrayOutputStream buffer) {
       this.buffer = buffer;
     }

     /**
      * Writes a single byte to the buffer.
      *
      * @param b The byte to write.
      * @throws IOException If an I/O error occurs.
      */
     @Override
     public void write(int b) throws IOException {
       buffer.write(b);
     }

     /**
      * Writes an array of bytes to the buffer.
      *
      * @param b The byte array to write.
      * @throws IOException If an I/O error occurs.
      */
     @Override
     public void write(byte[] b) throws IOException {
       buffer.write(b);
     }

     /**
      * Writes a subarray of bytes to the buffer.
      *
      * @param b   The byte array.
      * @param off The start offset in the array.
      * @param len The number of bytes to write.
      * @throws IOException If an I/O error occurs.
      */
     @Override
     public void write(byte[] b, int off, int len) throws IOException {
       buffer.write(b, off, len);
     }

     /**
      * Indicates if the stream is ready to be written.
      *
      * @return Always true.
      */
     @Override
     public boolean isReady() {
       return true;
     }

     /**
      * Not supported for this implementation.
      *
      * @param writeListener The WriteListener to set.
      * @throws UnsupportedOperationException Always thrown as WriteListener is not supported.
      */
     @Override
     public void setWriteListener(WriteListener writeListener) {
       throw new UnsupportedOperationException("WriteListener is not supported");
     }

     /**
      * Flushes the underlying buffer.
      *
      * @throws IOException If an I/O error occurs.
      */
     @Override
     public void flush() throws IOException {
       buffer.flush();
     }

     /**
      * Closes the underlying buffer.
      *
      * @throws IOException If an I/O error occurs.
      */
     @Override
     public void close() throws IOException {
       buffer.close();
       super.close();
     }
   }
 }
