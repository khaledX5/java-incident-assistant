package io.github.khaledx5.incidentassistant.web;

/** One invalid field of a request and what is wrong with it. */
record FieldViolation(String field, String message) {}
