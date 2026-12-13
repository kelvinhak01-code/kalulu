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
import zm.kalulu.core.PayoutCalculator;
import zm.kalulu.service.PayoutService;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Walks through the main journeys using the demo accounts:
 * food order -> restaurant -> bike driver -> delivered -> Sunday payout,
 * plus parcel vehicle choice, ride with stops, slots limit and background-check gate.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class FullFlowTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired PayoutService payouts;

    private String login(String phone, String password) throws Exception {
        return call(post("/api/auth/login"), null, "{\"phone\":\"" + phone + "\",\"password\":\"" + password + "\"}", 200)
                .path("token").asText();
    }

    /** Smallest thing that looks like a JPEG to the server. */
    static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 'J', 'F', 'I', 'F', 0, 1};

    String upload(String token, String kind) throws Exception {
        String s = mvc.perform(multipart("/api/files").file(new MockMultipartFile("file", "p.jpg", "image/jpeg", JPEG))
                        .param("kind", kind).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json.readTree(s).path("key").asText();
    }

    private JsonNode call(MockHttpServletRequestBuilder req, String token, String body, int expected) throws Exception {
        if (token != null) req.header("Authorization", "Bearer " + token);
        if (body != null) req.contentType(MediaType.APPLICATION_JSON).content(body);
        ResultActions r = mvc.perform(req).andExpect(status().is(expected));
        String s = r.andReturn().getResponse().getContentAsString();
        return s.isBlank() ? json.createObjectNode() : json.readTree(s);
    }

    @Test
    void foodDeliveryFromOrderToSundayPayout() throws Exception {
        String customer = login("0971000001", "demo123");
        String owner = login("0971000002", "demo123");
        String bike = login("0971000003", "demo123");
        String admin = login("0970000000", "admin12345");

        // Customer browses restaurants and the menu
        JsonNode restaurants = call(get("/api/public/restaurants"), null, null, 200);
        long restaurantId = restaurants.get(0).path("id").asLong();
        JsonNode menu = call(get("/api/public/restaurants/" + restaurantId + "/menu"), null, null, 200);
        long itemId = menu.get(0).path("id").asLong();
        double price = menu.get(0).path("price").asDouble();

        // Orders with mobile money -> payment link (dev mode)
        String order = "{\"serviceType\":\"FOOD_DELIVERY\",\"restaurantId\":" + restaurantId
                + ",\"items\":[{\"menuItemId\":" + itemId + ",\"quantity\":2}],"
                + "\"dropoff\":{\"label\":\"Home\",\"address\":\"Kabulonga\",\"lat\":-15.43,\"lng\":28.33},"
                + "\"paymentMethod\":\"MOBILE_MONEY\"}";
        JsonNode created = call(post("/api/orders"), customer, order, 200);
        long orderId = created.path("order").path("id").asLong();
        assertEquals("PENDING_PAYMENT", created.path("order").path("status").asText());
        assertEquals("BIKE", created.path("order").path("vehicleType").asText());
        assertEquals(price * 2, created.path("order").path("itemsTotal").asDouble(), 0.001);
        assertEquals(10, created.path("order").path("serviceFee").asDouble(), 0.001);

        // Simulated payment
        String txRef = created.path("txRef").asText();
        mvc.perform(get("/api/payments/dev-pay/" + txRef)).andExpect(status().isOk());
        assertEquals("PLACED", call(get("/api/orders/" + orderId), customer, null, 200).path("status").asText());

        // Restaurant accepts and prepares
        call(post("/api/restaurant-owner/orders/" + orderId + "/accept"), owner, null, 200);
        call(post("/api/restaurant-owner/orders/" + orderId + "/preparing"), owner, null, 200);

        // Bike driver goes online, sees and accepts the job
        call(post("/api/driver/online"), bike, "{\"online\":true,\"lat\":-15.42,\"lng\":28.29}", 200);
        JsonNode jobs = call(get("/api/driver/jobs"), bike, null, 200);
        assertTrue(jobs.size() >= 1);
        call(post("/api/driver/jobs/" + orderId + "/accept"), bike, null, 200);

        // Can't pick up before the food is ready
        call(post("/api/driver/jobs/" + orderId + "/picked-up"), bike, null, 400);
        call(post("/api/restaurant-owner/orders/" + orderId + "/ready"), owner, null, 200);
        call(post("/api/driver/jobs/" + orderId + "/picked-up"), bike, null, 200);

        // Live tracking
        call(post("/api/driver/location"), bike, "{\"lat\":-15.425,\"lng\":28.31}", 200);
        JsonNode tracked = call(get("/api/orders/" + orderId), customer, null, 200);
        assertEquals(-15.425, tracked.path("driverLat").asDouble(), 0.0001);
        assertEquals("Demo Bike Driver", tracked.path("driver").path("name").asText());

        // Proof of delivery: the PIN is shown to the customer only
        String pin = tracked.path("deliveryPin").asText();
        assertEquals(4, pin.length());
        JsonNode driverView = call(get("/api/driver/jobs/current"), bike, null, 200).path("order");
        assertTrue(driverView.path("deliveryPin").isNull());
        assertTrue(driverView.path("needsProof").asBoolean());
        call(post("/api/driver/jobs/" + orderId + "/delivered"), bike, null, 400);
        String wrong = pin.equals("0000") ? "1111" : "0000";
        JsonNode bad = call(post("/api/driver/jobs/" + orderId + "/delivered"), bike, "{\"pin\":\"" + wrong + "\"}", 400);
        assertTrue(bad.path("error").asText().contains("4 tries left"));

        // Delivered with the right PIN
        JsonNode done = call(post("/api/driver/jobs/" + orderId + "/delivered"), bike, "{\"pin\":\"" + pin + "\"}", 200);
        assertEquals("DELIVERED", done.path("status").asText());
        assertEquals("PIN", done.path("proofMethod").asText());

        // Ratings: customer rates driver and restaurant, driver and restaurant rate the customer
        JsonNode afterDelivery = call(get("/api/orders/" + orderId), customer, null, 200);
        assertEquals(2, afterDelivery.path("canRate").size());
        assertTrue(afterDelivery.path("deliveryPin").isNull()); // PIN not needed any more
        call(post("/api/orders/" + orderId + "/rate"), customer, "{\"target\":\"DRIVER\",\"stars\":5,\"comment\":\"Fast\"}", 200);
        call(post("/api/orders/" + orderId + "/rate"), customer, "{\"target\":\"DRIVER\",\"stars\":1}", 409);
        call(post("/api/orders/" + orderId + "/rate"), customer, "{\"target\":\"RESTAURANT\",\"stars\":4}", 200);
        call(post("/api/orders/" + orderId + "/rate"), customer, "{\"target\":\"CUSTOMER\",\"stars\":4}", 403);
        call(post("/api/orders/" + orderId + "/rate"), customer, "{\"target\":\"RESTAURANT\",\"stars\":9}", 400);
        call(post("/api/orders/" + orderId + "/rate"), bike, "{\"target\":\"CUSTOMER\",\"stars\":5}", 200);
        call(post("/api/orders/" + orderId + "/rate"), owner, "{\"target\":\"CUSTOMER\",\"stars\":3}", 200);
        JsonNode rated = call(get("/api/orders/" + orderId), customer, null, 200);
        assertEquals(0, rated.path("canRate").size());
        assertTrue(rated.path("driver").path("rating").asDouble() >= 1);
        assertTrue(call(get("/api/public/restaurants/" + restaurantId), null, null, 200).path("ratingCount").asInt() >= 1);
        double fare = done.path("deliveryFee").asDouble();

        // Earnings graph shows this week's money
        JsonNode earnings = call(get("/api/driver/earnings?period=WEEKLY"), bike, null, 200);
        assertEquals(fare, earnings.path("thisWeek").asDouble(), 0.001);
        assertEquals(12, earnings.path("bars").size());

        // Sunday payout for the current week
        LocalDate thisSunday = LocalDate.now(ZoneId.of("Africa/Lusaka"))
                .with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY));
        assertFalse(payouts.generateWeek(thisSunday).isEmpty());
        JsonNode list = call(get("/api/admin/payouts"), admin, null, 200);
        boolean found = false;
        for (JsonNode p : list) {
            if (p.path("payeeType").asText().equals("DRIVER") && p.path("payeePhone").asText().equals("0971000003")) {
                assertEquals(fare, p.path("net").asDouble(), 0.001);
                found = true;
            }
            if (p.path("payeeType").asText().equals("RESTAURANT")) {
                assertEquals(price * 2, p.path("net").asDouble(), 0.001);
            }
        }
        assertTrue(found);
        // Running again does not double-pay
        assertTrue(payouts.generateWeek(thisSunday).isEmpty());

        // Restaurant dashboard counts the order
        JsonNode dash = call(get("/api/restaurant-owner/dashboard"), owner, null, 200);
        assertTrue(dash.path("ordersToday").asLong() >= 1);
    }

    @Test
    void parcelsRidesAndRules() throws Exception {
        String customer = login("0971000001", "demo123");
        String p = "{\"serviceType\":\"PARCEL\",\"pickup\":{\"lat\":-15.41,\"lng\":28.28},"
                + "\"dropoff\":{\"lat\":-15.45,\"lng\":28.32},\"weightKg\":%s,"
                + "\"itemDescription\":\"Box\",\"paymentMethod\":\"CASH\"}";
        assertEquals("BIKE", call(post("/api/orders/quote"), customer, String.format(p, "5"), 200).path("vehicleType").asText());
        assertEquals("CAR", call(post("/api/orders/quote"), customer, String.format(p, "80"), 200).path("vehicleType").asText());
        assertEquals("TRUCK", call(post("/api/orders/quote"), customer, String.format(p, "900"), 200).path("vehicleType").asText());

        String ride = "{\"serviceType\":\"RIDE\",\"pickup\":{\"lat\":-15.41,\"lng\":28.28},"
                + "\"stops\":[{\"label\":\"Shoprite\",\"lat\":-15.40,\"lng\":28.30}],"
                + "\"dropoff\":{\"lat\":-15.45,\"lng\":28.32},\"paymentMethod\":\"CASH\"}";
        JsonNode r = call(post("/api/orders"), customer, ride, 200);
        assertEquals("PLACED", r.path("order").path("status").asText());
        assertEquals(1, r.path("order").path("stops").size());
        // Car driver takes the ride
        String car = login("0971000004", "demo123");
        call(post("/api/driver/online"), car, "{\"online\":true,\"lat\":-15.41,\"lng\":28.28}", 200);
        long rideId = r.path("order").path("id").asLong();
        assertEquals("DRIVER_ASSIGNED", call(post("/api/driver/jobs/" + rideId + "/accept"), car, null, 200).path("status").asText());

        // City to city needs two different cities
        String c2c = "{\"serviceType\":\"CITY_TO_CITY\",\"pickup\":{\"lat\":-15.41,\"lng\":28.28},"
                + "\"dropoff\":{\"lat\":-12.80,\"lng\":28.21},\"fromCity\":\"Lusaka\",\"toCity\":\"Lusaka\","
                + "\"weightKg\":10,\"itemDescription\":\"Documents\",\"paymentMethod\":\"CASH\"}";
        call(post("/api/orders/quote"), customer, c2c, 400);
        call(post("/api/orders/quote"), customer, c2c.replace("\"toCity\":\"Lusaka\"", "\"toCity\":\"Kitwe\""), 200);

        // New driver cannot go online until the background check is CLEARED
        String reg = "{\"fullName\":\"New Driver\",\"phone\":\"0961234567\",\"password\":\"secret1\",\"role\":\"DRIVER\"}";
        String newDriver = call(post("/api/auth/register"), null, reg, 200).path("token").asText();
        String profile = "{\"vehicleType\":\"BIKE\",\"licenceNumber\":\"L1\",\"nrcNumber\":\"123456/10/1\","
                + "\"policeClearanceNumber\":\"PC1\",\"consentToBackgroundCheck\":true,"
                + "\"mobileMoneyNumber\":\"0961234567\",\"mobileMoneyNetwork\":\"MTN\"%s}";
        // Document photos are required
        call(put("/api/driver/profile"), newDriver, String.format(profile, ""), 400);
        String docs = ",\"licencePhotoKey\":\"" + upload(newDriver, "DRIVER_DOC") + "\",\"nrcPhotoKey\":\""
                + upload(newDriver, "DRIVER_DOC") + "\",\"policeClearancePhotoKey\":\"" + upload(newDriver, "DRIVER_DOC") + "\"";
        JsonNode saved = call(put("/api/driver/profile"), newDriver, String.format(profile, docs), 200);
        assertTrue(saved.path("licencePhotoUrl").asText().startsWith("/api/files/"));
        call(post("/api/driver/online"), newDriver, "{\"online\":true}", 403);

        // Admin cannot clear a driver with a flagged offence
        String admin = login("0970000000", "admin12345");
        JsonNode pending = call(get("/api/admin/drivers?status=PENDING"), admin, null, 200);
        long profileId = pending.get(0).path("id").asLong();
        call(post("/api/admin/drivers/" + profileId + "/review"), admin,
                "{\"decision\":\"CLEARED\",\"flaggedOffences\":[\"THEFT\"]}", 400);
        call(post("/api/admin/drivers/" + profileId + "/review"), admin, "{\"decision\":\"CLEARED\"}", 200);
        call(post("/api/driver/online"), newDriver, "{\"online\":true}", 200);

        // Customers cannot open admin pages; nobody can register as admin
        call(get("/api/admin/overview"), customer, null, 403);
        call(post("/api/auth/register"), null,
                "{\"fullName\":\"X\",\"phone\":\"0961111111\",\"password\":\"secret1\",\"role\":\"ADMIN\"}", 403);
    }

    @Test
    void freePlanHas15Slots() throws Exception {
        String reg = "{\"fullName\":\"Cafe Owner\",\"phone\":\"0955555555\",\"password\":\"secret1\",\"role\":\"RESTAURANT\"}";
        String owner = call(post("/api/auth/register"), null, reg, 200).path("token").asText();
        call(put("/api/restaurant-owner/restaurant"), owner,
                "{\"name\":\"Test Cafe\",\"city\":\"Lusaka\",\"lat\":-15.4,\"lng\":28.3}", 200);
        for (int i = 1; i <= 15; i++) {
            call(post("/api/restaurant-owner/menu"), owner, "{\"name\":\"Item " + i + "\",\"price\":10}", 200);
        }
        JsonNode err = call(post("/api/restaurant-owner/menu"), owner, "{\"name\":\"Item 16\",\"price\":10}", 400);
        assertTrue(err.path("error").asText().contains("Upgrade"));

        // Paying for STANDARD (dev mode) unlocks 25 slots
        JsonNode plan = call(post("/api/restaurant-owner/plan"), owner, "{\"plan\":\"STANDARD\"}", 200);
        mvc.perform(get("/api/payments/dev-pay/" + plan.path("txRef").asText())).andExpect(status().isOk());
        call(post("/api/restaurant-owner/menu"), owner, "{\"name\":\"Item 16\",\"price\":10}", 200);
        assertEquals("STANDARD", call(get("/api/restaurant-owner/dashboard"), owner, null, 200)
                .path("restaurant").path("plan").asText());
    }
}
