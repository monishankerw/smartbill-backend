package com.smartbill.product;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ProductCsvAndImageIntegrationTest extends ProductTestBase {

    private static MockMultipartFile csv(String text) {
        return new MockMultipartFile("file", "products.csv", "text/csv", text.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void importAppliesValidRowsReportsBadOnesAndUpsertsBySku() throws Exception {
        createProduct("Old Tea Name", "TEA-100", null);
        String file = """
                name,sku,barcode,unit,hsnCode,gstRate,mrp,sellingPrice,priceIncludesTax,description
                Toor Dal 1kg,DAL-1,8900000000011,PCS,0713,5,180,165,true,Arhar dal
                Loose Sugar,SUG-L,,KG,1701,5,,44.50,yes,
                Tea 250g,tea-100,,PCS,0902,5,150,140,true,renamed
                Bad Unit,BAD-1,,BOTTLE,,5,,10,true,
                Bad GST,BAD-2,,PCS,,13,,10,true,
                Dup SKU,DAL-1,,PCS,,5,,10,true,
                ,NONAME,,PCS,,5,,10,true,
                """;
        mvc.perform(multipart("/api/v1/products/import").file(csv(file)).with(owner()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rows").value(7))
                .andExpect(jsonPath("$.data.created").value(2))
                .andExpect(jsonPath("$.data.updated").value(1))
                .andExpect(jsonPath("$.data.failed").value(4))
                .andExpect(jsonPath("$.data.errors[?(@.row == 5)].field").value("unit"))
                .andExpect(jsonPath("$.data.errors[?(@.row == 6)].field").value("gstRate"))
                .andExpect(jsonPath("$.data.errors[?(@.row == 7)].message").value("Duplicate SKU in this file"));
        mvc.perform(get("/api/v1/products/sku/TEA-100").with(owner()))
                .andExpect(jsonPath("$.data.name").value("Tea 250g"));
        mvc.perform(get("/api/v1/products/sku/SUG-L").with(owner()))
                .andExpect(jsonPath("$.data.sellingPrice").value(44.5))
                .andExpect(jsonPath("$.data.allowDecimalQuantity").value(true));
    }

    @Test
    void dryRunValidatesWithoutSavingAndMissingColumnsAreRejected() throws Exception {
        mvc.perform(multipart("/api/v1/products/import").file(csv("name,sku,unit,gstRate,sellingPrice\nRice,RICE-9,PCS,5,50\n"))
                        .param("dryRun", "true").with(owner()))
                .andExpect(jsonPath("$.data.dryRun").value(true))
                .andExpect(jsonPath("$.data.created").value(1));
        mvc.perform(get("/api/v1/products/sku/RICE-9").with(owner())).andExpect(status().isNotFound());
        assertThat(jdbc.queryForObject("select count(*) from outbox_events where tenant_id = ?", Integer.class, tenantId)).isZero();

        mvc.perform(multipart("/api/v1/products/import").file(csv("name,sku\nRice,RICE-9\n")).with(owner()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].message").value(org.hamcrest.Matchers.containsString("unit")));
    }

    @Test
    void exportNeutralisesFormulasAndCanBeImportedBack() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/products")
                .with(owner()).contentType(MediaType.APPLICATION_JSON)
                .content(productJson("=HYPERLINK(\\\"http://evil\\\")", "EVIL-1", null, pcs, "18", null, "10", true)))
                .andExpect(status().isCreated());
        createProduct("Biscuits", "BIS-1", "44445555");

        MvcResult result = mvc.perform(get("/api/v1/products/export").with(owner()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("products.csv")))
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andReturn();
        String exported = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(exported).startsWith("﻿name,sku,barcode");
        assertThat(exported).contains("\"'=HYPERLINK(\"\"http://evil\"\")\"").contains("44445555");

        mvc.perform(multipart("/api/v1/products/import").file(csv(exported)).with(owner()))
                .andExpect(jsonPath("$.data.failed").value(0))
                .andExpect(jsonPath("$.data.updated").value(2))
                .andExpect(jsonPath("$.data.created").value(0));
    }

    @Test
    void imagesAreTypeCheckedLimitedServedAndDeleted() throws Exception {
        String product = createProduct("Soap", "SOAP-1", null);
        String body = mvc.perform(multipart("/api/v1/products/" + product + "/images")
                        .file(new MockMultipartFile("file", "front.png", "image/png", TestSupport.PNG)).with(owner()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.contentType").value("image/png"))
                .andReturn().getResponse().getContentAsString();
        String imageId = JsonPath.read(body, "$.data.id");
        String url = JsonPath.read(body, "$.data.url");

        mvc.perform(get(url).with(TestSupport.user(tenantId, "CASHIER")))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andExpect(content().bytes(TestSupport.PNG));
        mvc.perform(get("/api/v1/products/" + product).with(owner()))
                .andExpect(jsonPath("$.data.images[0].id").value(imageId));

        mvc.perform(multipart("/api/v1/products/" + product + "/images")
                        .file(new MockMultipartFile("file", "evil.png", "image/png", "<script>alert(1)</script>".getBytes()))
                        .with(owner()))
                .andExpect(status().isUnsupportedMediaType());
        byte[] huge = new byte[2 * 1024 * 1024 + 10];
        System.arraycopy(TestSupport.PNG, 0, huge, 0, TestSupport.PNG.length);
        mvc.perform(multipart("/api/v1/products/" + product + "/images")
                        .file(new MockMultipartFile("file", "big.png", "image/png", huge)).with(owner()))
                .andExpect(status().isPayloadTooLarge());
        for (int i = 0; i < 4; i++) {
            mvc.perform(multipart("/api/v1/products/" + product + "/images")
                    .file(new MockMultipartFile("file", "p" + i + ".png", "image/png", TestSupport.PNG)).with(owner()))
                    .andExpect(status().isCreated());
        }
        mvc.perform(multipart("/api/v1/products/" + product + "/images")
                        .file(new MockMultipartFile("file", "sixth.png", "image/png", TestSupport.PNG)).with(owner()))
                .andExpect(status().isUnprocessableEntity());

        String other = UUID.randomUUID().toString();
        mvc.perform(get(url).with(TestSupport.user(other, "SHOP_OWNER"))).andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/products/" + product + "/images/" + imageId).with(owner())).andExpect(status().isOk());
        mvc.perform(get(url).with(owner())).andExpect(status().isNotFound());
    }
}
