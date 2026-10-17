package com.dismal.distribuciones.modules.reports.dto;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class PriceListColumnSelectionTest {
    @Test
    void defaultExportContainsOnlyEcuadorPrices() {
        var selection = PriceListColumnSelection.all();
        assertThat(selection.includeEcFinalPrice()).isTrue();
        assertThat(selection.includeEcDistributorPrice()).isTrue();
        assertThat(selection.includePeFinalPrice()).isFalse();
        assertThat(selection.includePeDistributorPrice()).isFalse();
    }

    @Test
    void legacyRequestsCannotEnableRetiredPrices() {
        var selection = new PriceListColumnSelection(false, false, true, true, true);
        assertThat(selection.includePeFinalPrice()).isFalse();
        assertThat(selection.includePeDistributorPrice()).isFalse();
        assertThat(selection.hasAnyPrice()).isFalse();
    }
}
