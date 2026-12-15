package com.calinfo.naoaudit.assignment.impl;

import com.calinfo.naoaudit.assignment.ReceiptSchemaDto;
import tools.jackson.databind.json.JsonMapper;

/** Format privé des définitions publiées et des instantanés des missions, identique sur PostgreSQL et sur H2. */
final class ReceiptSchemaCodec {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private ReceiptSchemaCodec() { }

    static ReceiptSchemaDto read(String raw) { return JSON.readValue(raw, ReceiptSchemaDto.class); }
    static String write(ReceiptSchemaDto value) { return JSON.writeValueAsString(value); }
}
