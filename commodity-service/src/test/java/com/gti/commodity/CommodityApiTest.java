package com.gti.commodity;

import static org.hamcrest.Matchers.greaterThan;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class CommodityApiTest {

    @Autowired
    MockMvc mvc;

    @Test
    void listsTheTenSeededCommodities() throws Exception {
        mvc.perform(get("/api/commodities"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(10)))
            .andExpect(jsonPath("$[*].slug", hasItem("crude-oil")));
    }

    @Test
    void returnsPriceSeriesWithUnitCurrencyAndSource() throws Exception {
        mvc.perform(get("/api/commodities/copper/prices").param("from", "2022-01-01").param("to", "2022-12-31"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.currency").value("USD"))
            .andExpect(jsonPath("$.unit").value("metric ton"))
            .andExpect(jsonPath("$.source").value("SAMPLE-SYNTHETIC"))
            .andExpect(jsonPath("$.observations").value(12));
    }

    @Test
    void filtersTradeFlowsByYearAndFlow() throws Exception {
        mvc.perform(get("/api/commodities/wheat/trade").param("year", "2022").param("flow", "Export"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.hsCode").value("1001"))
            .andExpect(jsonPath("$.rows", greaterThan(0)))
            .andExpect(jsonPath("$.flows[*].flow", hasItem("Export")));
    }

    @Test
    void compareWarnsWhenUnitsDiffer() throws Exception {
        mvc.perform(get("/api/commodities/compare").param("a", "gold").param("b", "copper"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.warnings[0]").value(org.hamcrest.Matchers.containsString("Units differ")));
    }

    @Test
    void unknownCommodityIs404() throws Exception {
        mvc.perform(get("/api/commodities/unobtainium"))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.message").value("Commodity not found: unobtainium"));
    }

    @Test
    void invalidFlowIs400() throws Exception {
        mvc.perform(get("/api/commodities/wheat/trade").param("flow", "sideways"))
            .andExpect(status().isBadRequest());
    }

    @Test
    void reversedDateRangeIs400() throws Exception {
        mvc.perform(get("/api/commodities/gold/prices").param("from", "2024-01-01").param("to", "2020-01-01"))
            .andExpect(status().isBadRequest());
    }
}
