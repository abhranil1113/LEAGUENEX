package com.leaguenex.common.lookup;

import java.util.List;

public final class LookupDtos {

    private LookupDtos() {}

    public record EnumValueResponse(
            String code,
            String label
    ) {}

    public record EnumLookupResponse(
            String enumType,
            List<EnumValueResponse> values
    ) {}

    public record CountryResponse(
            String code,
            String name
    ) {}
}
