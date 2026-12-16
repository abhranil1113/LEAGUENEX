package com.leaguenex.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.leaguenex.common.exception.BusinessRuleException;
import com.leaguenex.common.exception.ResourceNotFoundException;
import com.leaguenex.common.lookup.LookupDtos.CountryResponse;
import com.leaguenex.common.lookup.LookupDtos.EnumLookupResponse;
import com.leaguenex.common.lookup.LookupService;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class LookupServiceTest {

    private LookupService lookupService;

    @BeforeEach
    void setUp() {
        lookupService = new LookupService();
    }

    @Test
    void getEnumValuesReturnsExpectedCodesAndLabels() {
        EnumLookupResponse response = lookupService.getEnumValues("transfer_type");

        assertThat(response.enumType()).isEqualTo("transfer_type");
        assertThat(response.values()).extracting("code")
                .containsExactly("PERMANENT", "LOAN", "FREE_AGENT", "EMERGENCY");
        assertThat(response.values()).extracting("label")
                .containsExactly("Permanent", "Loan", "Free Agent", "Emergency");
    }

    @Test
    void getEnumValuesNormalizesCaseAndHyphens() {
        EnumLookupResponse response = lookupService.getEnumValues("Result-Type");

        assertThat(response.enumType()).isEqualTo("result_type");
        assertThat(response.values()).extracting("code")
                .contains("HOME_WIN", "AWAY_WIN", "DRAW", "TIE");
    }

    @Test
    void getEnumValuesRejectsUnsupportedEnumType() {
        assertThatThrownBy(() -> lookupService.getEnumValues("java.lang.Runtime"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void getEnumValuesRejectsBlankEnumType() {
        assertThatThrownBy(() -> lookupService.getEnumValues("   "))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void getCountriesReturnsCompleteIso2List() {
        List<CountryResponse> countries = lookupService.getCountries();

        assertThat(countries).hasSizeGreaterThan(200);
        assertThat(countries).allSatisfy(c -> {
            assertThat(c.code()).matches("^[A-Z]{2}$");
            assertThat(c.name()).isNotBlank();
        });
        assertThat(countries).extracting(CountryResponse::code).contains("IN", "US", "GB");
    }
}
