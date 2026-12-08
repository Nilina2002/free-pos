package com.freepos.v1.product;

import java.util.List;

public record ImportResult(int created, int updated, List<String> errors) {}
