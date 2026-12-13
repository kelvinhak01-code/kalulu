package zm.kalulu;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Photo uploads, proof-of-delivery photo, automatic refunds, SOS and push device registration. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class UpgradesTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private String login(String phone, String password) throws Exception {
        return call(post("/api/auth/login"), null, "{\"phone\":\"" + phone + "\",\"password\":\"" + password + "\"}", 200)
                .path("token").asText();
    }

    private JsonNode call(MockHttpServletRequestBuilder req, String token, String body, int expected) throws Exception {
        if (token != null) req.header("Authorization", "Bearer " + token);
        if (body != null) req.contentType(MediaType.APPLICATION_JSON).content(body);
        ResultActions r = mvc.perform(req).andExpect(status().is(expected));
        String s = r.andReturn().getResponse().getContentAsString();
        return s.isBlank() || !s.trim().startsWith("{") && !s.trim().startsWith("[") ? json.createObjectNode() : json.readTree(s);
    }

    private JsonNode upload(String token, String kind, byte[] data, int expected) throws Exception {
        var req = multipart("/api/files").file(new MockMultipartFile("file", "p.jpg", "image/jpeg", data)).param("kind", kind);
        if (token != null) req.header("Authorization", "Bearer " + token);
        String s = mvc.perform(req).andExpect(status().is(expected)).andReturn().getResponse().getContentAsString();
        return s.isBlank() ? json.createObjectNode() : json.readTree(s);
    }

    private static int nextPhone = 0;

    /** A new driver who passed the background check, so tests don't share the demo drivers. */
    private String newClearedDriver(String vehicle) throws Exception {
        String phone = "09770000" + String.format("%02d", nextPhone++);
        String token = call(post("/api/auth/register"), null, "{\"fullName\":\"Test " + vehicle + "\",\"phone\":\"" + phone
                + "\",\"password\":\"secret1\",\"role\":\"DRIVER\"}", 200).path("token").asText();
        String k1 = upload(token, "DRIVER_DOC", FullFlowTest.JPEG, 200).path("key").asText();
        String k2 = upload(token, "DRIVER_DOC", FullFlowTest.JPEG, 200).path("key").asText();
        String k3 = upload(token, "DRIVER_DOC", FullFlowTest.JPEG, 200).path("key").asText();
        long profileId = call(put("/api/driver/profile"), token, "{\"vehicleType\":\"" + vehicle + "\",\"plateNumber\":\"T "
                + phone + "\",\"licenceNumber\":\"L\",\"nrcNumber\":\"N\",\"policeClearanceNumber\":\"P\","
                + "\"consentToBackgroundCheck\":true,\"mobileMoneyNumber\":\"" + phone + "\",\"mobileMoneyNetwork\":\"MTN\","
                + "\"licencePhotoKey\":\"" + k1 + "\",\"nrcPhotoKey\":\"" + k2 + "\",\"policeClearancePhotoKey\":\"" + k3 + "\"}", 200)
                .path("id").asLong();
        call(post("/api/admin/drivers/" + profileId + "/review"), login("0970000000", "admin12345"),
                "{\"decision\":\"CLEARED\"}", 200);
        return token;
    }

    private static final String PARCEL = "{\"serviceType\":\"PARCEL\",\"pickup\":{\"lat\":-15.41,\"lng\":28.28},"
            + "\"dropoff\":{\"lat\":-15.45,\"lng\":28.32},\"weightKg\":3,\"itemDescription\":\"Shoes\","
            + "\"paymentMethod\":\"%s\"}";

    @Test
    void photoUploadsAreCheckedAndPrivatePhotosStayPrivate() throws Exception {
        String owner = login("0971000002", "demo123");
        String customer = login("0971000001", "demo123");

        // Menu photo: restaurant only, public link works without logging in
        JsonNode menuPhoto = upload(owner, "MENU", FullFlowTest.JPEG, 200);
        String url = menuPhoto.path("url").asText();
        assertTrue(url.startsWith("/api/public/files/"));
        mvc.perform(get(url)).andExpect(status().isOk()).andExpect(header().string("Content-Type", "image/jpeg"));
        upload(customer, "MENU", FullFlowTest.JPEG, 403);
        upload(null, "MENU", FullFlowTest.JPEG, 401);

        // Not a picture -> refused
        upload(owner, "MENU", "<script>alert(1)</script>".getBytes(), 400);

        // Driver documents are private: not on the public link, not for other users
        String bike = login("0971000003", "demo123");
        String doc = upload(bike, "DRIVER_DOC", FullFlowTest.JPEG, 200).path("key").asText();
        mvc.perform(get("/api/public/files/" + doc)).andExpect(status().isNotFound());
        call(get("/api/files/" + doc), customer, null, 404);
        mvc.perform(get("/api/files/" + doc).header("Authorization", "Bearer " + bike)).andExpect(status().isOk());
        mvc.perform(get("/api/files/" + doc).header("Authorization", "Bearer " + login("0970000000", "admin12345")))
                .andExpect(status().isOk());
    }

    @Test
    void deliveryPhotoWhenNobodyIsHome() throws Exception {
        String customer = login("0971000001", "demo123");
        String bike = newClearedDriver("BIKE");
        long id = call(post("/api/orders"), customer, String.format(PARCEL, "CASH"), 200).path("order").path("id").asLong();
        call(post("/api/driver/online"), bike, "{\"online\":true,\"lat\":-15.41,\"lng\":28.28}", 200);
        call(post("/api/driver/jobs/" + id + "/accept"), bike, null, 200);
        call(post("/api/driver/jobs/" + id + "/picked-up"), bike, null, 200);

        // Someone else's photo key is refused
        String other = upload(login("0971000004", "demo123"), "DELIVERY_PROOF", FullFlowTest.JPEG, 200).path("key").asText();
        call(post("/api/driver/jobs/" + id + "/delivered"), bike, "{\"photoKey\":\"" + other + "\"}", 400);

        String photo = upload(bike, "DELIVERY_PROOF", FullFlowTest.JPEG, 200).path("key").asText();
        JsonNode done = call(post("/api/driver/jobs/" + id + "/delivered"), bike, "{\"photoKey\":\"" + photo + "\"}", 200);
        assertEquals("PHOTO", done.path("proofMethod").asText());

        // The customer can see the photo; another customer can't
        String photoUrl = call(get("/api/orders/" + id), customer, null, 200).path("proofPhotoUrl").asText();
        mvc.perform(get(photoUrl).header("Authorization", "Bearer " + customer)).andExpect(status().isOk());
        String stranger = call(post("/api/auth/register"), null,
                "{\"fullName\":\"Stranger\",\"phone\":\"0962222222\",\"password\":\"secret1\",\"role\":\"CUSTOMER\"}", 200)
                .path("token").asText();
        call(get(photoUrl), stranger, null, 404);
    }

    @Test
    void cancelledPaidOrdersAreRefundedAutomatically() throws Exception {
        String customer = login("0971000001", "demo123");
        String admin = login("0970000000", "admin12345");

        // Paid, then cancelled by the customer -> full refund (dev mode simulates Flutterwave)
        JsonNode created = call(post("/api/orders"), customer, String.format(PARCEL, "MOBILE_MONEY"), 200);
        long id = created.path("order").path("id").asLong();
        mvc.perform(get("/api/payments/dev-pay/" + created.path("txRef").asText())).andExpect(status().isOk());
        assertEquals("PAID", call(get("/api/orders/" + id), customer, null, 200).path("paymentStatus").asText());
        JsonNode cancelled = call(post("/api/orders/" + id + "/cancel"), customer, null, 200);
        assertEquals("CANCELLED", cancelled.path("status").asText());
        assertEquals("REFUNDED", call(get("/api/orders/" + id), customer, null, 200).path("paymentStatus").asText());

        // Cancelled while waiting for payment, then the payment comes in late -> refunded too
        JsonNode late = call(post("/api/orders"), customer, String.format(PARCEL, "MOBILE_MONEY"), 200);
        long lateId = late.path("order").path("id").asLong();
        call(post("/api/orders/" + lateId + "/cancel"), customer, null, 200);
        mvc.perform(get("/api/payments/dev-pay/" + late.path("txRef").asText())).andExpect(status().isOk());
        assertEquals("REFUNDED", call(get("/api/orders/" + lateId), customer, null, 200).path("paymentStatus").asText());

        // Admin can trigger it again safely: nothing happens twice
        assertEquals("REFUNDED", call(post("/api/admin/orders/" + id + "/refund"), admin, null, 200)
                .path("paymentStatus").asText());

        // Customer was told
        JsonNode notes = call(get("/api/notifications"), customer, null, 200);
        boolean told = false;
        for (JsonNode n : notes.path("items")) told |= n.path("title").asText().equals("Refund sent");
        assertTrue(told);
    }

    @Test
    void sosDuringARideAlertsAdmins() throws Exception {
        String customer = login("0971000001", "demo123");
        String car = newClearedDriver("CAR");
        String admin = login("0970000000", "admin12345");
        String ride = "{\"serviceType\":\"RIDE\",\"pickup\":{\"lat\":-15.41,\"lng\":28.28},"
                + "\"dropoff\":{\"lat\":-15.45,\"lng\":28.32},\"paymentMethod\":\"CASH\"}";
        long id = call(post("/api/orders"), customer, ride, 200).path("order").path("id").asLong();

        // Not before a driver is on the way
        call(post("/api/orders/" + id + "/sos"), customer, "{}", 400);
        call(post("/api/driver/online"), car, "{\"online\":true,\"lat\":-15.41,\"lng\":28.28}", 200);
        call(post("/api/driver/jobs/" + id + "/accept"), car, null, 200);
        call(post("/api/driver/jobs/" + id + "/picked-up"), car, null, 200);

        JsonNode a = call(post("/api/orders/" + id + "/sos"), customer, "{\"lat\":-15.42,\"lng\":28.29}", 200);
        // Pressing again updates the same alert
        JsonNode again = call(post("/api/orders/" + id + "/sos"), customer, "{\"lat\":-15.43,\"lng\":28.30}", 200);
        assertEquals(a.path("id").asLong(), again.path("id").asLong());
        assertEquals(-15.43, again.path("lat").asDouble(), 0.0001);

        // Strangers can't
        String stranger = call(post("/api/auth/register"), null,
                "{\"fullName\":\"Other\",\"phone\":\"0963333333\",\"password\":\"secret1\",\"role\":\"CUSTOMER\"}", 200)
                .path("token").asText();
        call(post("/api/orders/" + id + "/sos"), stranger, "{}", 403);

        // Admin sees it, gets notified, and resolves it
        assertTrue(call(get("/api/admin/overview"), admin, null, 200).path("openSos").asLong() >= 1);
        JsonNode list = call(get("/api/admin/sos"), admin, null, 200);
        assertEquals(id, list.get(0).path("orderId").asLong());
        JsonNode notes = call(get("/api/notifications"), admin, null, 200);
        assertTrue(notes.path("items").get(0).path("title").asText().startsWith("SOS"));
        JsonNode resolved = call(post("/api/admin/sos/" + a.path("id").asLong() + "/resolve"), admin,
                "{\"note\":\"Called the passenger, all fine\"}", 200);
        assertNotNull(resolved.path("resolvedAt").asText(null));
        call(get("/api/admin/sos"), customer, null, 403);

        // Rides don't need a PIN at the end
        assertEquals("DELIVERED", call(post("/api/driver/jobs/" + id + "/delivered"), car, null, 200).path("status").asText());
        assertEquals("999", call(get("/api/public/config"), null, null, 200).path("emergencyNumber").asText());
    }

    @Test
    void phonesRegisterForPush() throws Exception {
        String customer = login("0971000001", "demo123");
        JsonNode r = call(post("/api/devices"), customer, "{\"token\":\"test-token-123\",\"platform\":\"android\"}", 200);
        assertFalse(r.path("pushEnabled").asBoolean()); // no Firebase keys in tests
        call(post("/api/devices/remove"), customer, "{\"token\":\"test-token-123\"}", 200);
    }
}
