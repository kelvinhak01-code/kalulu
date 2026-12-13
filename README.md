# Kalulu

Kalulu is a super app for Zambia: food delivery, pickups, rides, parcels, city-to-city delivery and bulk business delivery.

| Folder | What it is |
|---|---|
| `backend/` | Java 17 + Spring Boot server (the "brain"): accounts, orders, prices, payments, payouts |
| `app/` | Flutter app for Android and iPhone. One app; what you see depends on how you log in |

## The 8 features and where they live

| Feature | In the app | In the backend |
|---|---|---|
| **Kalu Eats (food delivery)** | Customer › Kalu Eats | `OrderService` (FOOD_DELIVERY) |
| **Pickups** | Customer › Pickup | `OrderService` (PICKUP) |
| **Rides + stops** | Customer › Rides (up to 3 stops) | `OrderService` (RIDE) |
| **Kalu Deli (bike / car / truck by weight)** | Customer › Kalu Deli | `PricingCalculator.vehicleFor` |
| **City to city** | Customer › City to city | `OrderService` (CITY_TO_CITY) |
| **Business (bulk) delivery** | Customer › Business delivery (shown first for Business accounts) | `OrderService` (BULK) |
| **Navigation** | Places tab (saved places + directions), map pin picker, "Navigate" buttons for drivers | `/api/places` |
| **Order tracking** | Live map for customers, restaurant Dashboard (orders today/week/month, sales, top items) | `RestaurantService.dashboard` |

The four account types each get their own part of the app:

- **Customer / Business:** order, pay and track.
- **Restaurant:** dashboard, incoming orders (accept, preparing, ready, collected), menu slots and plan.
- **Driver:** background check form, go online, accept jobs, navigate, mark picked up and delivered, earnings graph (weekly, monthly, annual) and Sunday payouts.
- **Admin:** overview, background checks, approve restaurants, set PRO plans, Sunday payouts, all orders.

## Money rules (as in your plan)

- **Every payment goes through Flutterwave**: Airtel Money, MTN MoMo, Zamtel or card. Customers can also choose cash.
- **Drivers keep 100% of the trip fare.** Kalulu takes no percentage.
- **Kalulu charges a flat service fee on every ride, delivery and pickup.** It is K10, set in `application.yml` under `kalulu.pricing.service-fee`.
- **Restaurant plans:**
  - Free: 15 slots
  - Standard: K2,500, 25 slots
  - Plus: K4,500, 45 slots
  - Premium: K30,000, unlimited slots
  - PRO: K50,000–150,000, set by an admin after a conversation

  Adding item 16 on the Free plan is blocked with an "Upgrade your plan" message. When a paid plan runs out, the restaurant falls back to Free automatically.
- **Sunday payouts:** every Sunday at 06:00 (Lusaka time), payouts are created for the week Sunday to Saturday:
  - Drivers get their fares.
  - Restaurants get their food sales.
  - If a driver collected cash, that cash is subtracted, because it belongs to the restaurant and Kalulu. A negative total means the driver owes Kalulu.
- **Background checks:** a driver must consent and give their licence, NRC and police clearance number. An admin reviews them against your list: theft, murder or attempted murder, domestic violence, rape, human trafficking, drug trafficking and serious physical assault. A driver with any of these can't be cleared, and can't go online until cleared.

---

## 1. Install the tools (once)

- **Java JDK 17 or newer:** https://adoptium.net
- **Maven:** https://maven.apache.org/download.cgi (or use IntelliJ IDEA, which includes it)
- **Flutter:** https://docs.flutter.dev/get-started/install. Run `flutter doctor` and fix what it lists.
- **Android Studio**, for the Android emulator

## 2. Run the backend

```bash
cd backend
mvn spring-boot:run
```

The server starts on http://localhost:8080. The first start creates demo accounts.

| Login (phone) | Password | Account |
|---|---|---|
| 0970000000 | admin12345 | Admin |
| 0971000001 | demo123 | Customer |
| 0971000002 | demo123 | Restaurant (Kalulu Grill, approved, 6 menu items) |
| 0971000003 | demo123 | Bike driver (cleared) |
| 0971000004 | demo123 | Car driver (cleared) |
| 0971000005 | demo123 | Business |

**Run the tests:**

```bash
mvn test
```

The tests walk a full food order: order → pay → restaurant → driver → delivered → Sunday payout. They also cover:
- vehicle choice by weight
- rides with stops
- the background check gate
- the 15-slot limit

> **Important for testing payments on an emulator:** start the backend with
> `KALULU_PUBLIC_URL=http://10.0.2.2:8080 mvn spring-boot:run`
> (Windows PowerShell: `$env:KALULU_PUBLIC_URL="http://10.0.2.2:8080"; mvn spring-boot:run`).
> Then the "payment page" link opens from the emulator. With no Flutterwave key set, payments are **simulated**: opening the link marks the order as paid.

## 3. Run the app

```bash
cd app
flutter create --org zm.kalulu --project-name kalulu --platforms=android,ios,web .
dart run tool/setup_platforms.dart
flutter pub get
flutter run
```

- `flutter create .` makes the Android and iOS folders.
- The setup script adds the location, internet and phone-call permissions.
- The app talks to `http://10.0.2.2:8080`, which is your computer as seen from the Android emulator.
- On a real phone on the same Wi-Fi, use your computer's IP address instead:
  `flutter run --dart-define=API_URL=http://192.168.1.20:8080`
- **Admin panel in a browser:** `flutter run -d chrome --dart-define=API_URL=http://localhost:8080`

**Try it:**
1. Log in as the customer and order from Kalulu Grill with mobile money.
2. Open the payment link.
3. Log in as the restaurant (on a second emulator, or log out and back in). Accept the order, then press "Start preparing".
4. Log in as the bike driver, go online and accept the job.
5. The restaurant marks the food ready.
6. The driver presses "Picked up", then "Delivered".

## 4. Going live

1. **Flutterwave:** create an account at https://flutterwave.com, finish business verification, then set:
   - `FLW_SECRET_KEY`: your secret key
   - `FLW_WEBHOOK_HASH`: any secret word. Put the same word in Dashboard › Settings › Webhooks, with the URL `https://YOUR-SERVER/api/payments/webhook`
   - Automatic Sunday transfers to mobile money: confirm the Zambian mobile money bank codes with Flutterwave, put them in `FLW_BANK_MTN`, `FLW_BANK_AIRTEL` and `FLW_BANK_ZAMTEL`, and set `transfers-enabled: true`. Until then, admins pay manually and record the transaction ID in the Payouts tab.
2. **Database:** run `docker compose up -d` (PostgreSQL), then start the backend with `--spring.profiles.active=prod`. Use `DATABASE_URL`, `DATABASE_USER` and `DATABASE_PASSWORD` for a hosted database.
3. **Secrets:** set `KALULU_JWT_SECRET` (a long random text), `KALULU_ADMIN_PHONE` and `KALULU_ADMIN_PASSWORD`. Never use the defaults in production.
4. **HTTPS:** host the backend behind HTTPS, set `KALULU_PUBLIC_URL`, and build the app with `--dart-define=API_URL=https://...`. Then remove the "allow http" lines the setup script added (`usesCleartextTraffic` on Android, `NSAllowsArbitraryLoads` on iOS).
5. **Stores:** `flutter build appbundle` (Play Store) and `flutter build ipa` (App Store; needs a Mac).
6. **Maps:** the app uses free OpenStreetMap tiles. Their usage policy limits heavy commercial use, so switch to a paid tile provider (e.g. Mapbox, MapTiler) before a big launch. Change `urlTemplate` in `map_picker_screen.dart`.

## Things to confirm or change (my assumptions)

- **Fares:**
  - Bike: K15 + K6/km
  - Car: K30 + K10/km
  - Truck: K150 + K25/km
  - Rides: K25 + K9/km + K10 per stop
  - City to city: base + K2/km + K3/kg

  Edit them in `backend/.../core/PricingCalculator.java`.
- **Weight limits:** bikes up to 20 kg, cars up to 500 kg, trucks above that. Set in `application.yml`.
- **Service fee:** K10 per transaction.
- **Plan billing:** plans are priced **per month** (30 days).
- **Distance:** distance is the straight line × 1.3. For exact road distance later, add a routing service (Google Directions, OSRM).

## Added in the December 2026 upgrade

- **Photos:** restaurants upload menu and logo photos; drivers upload photos of their licence, NRC and police
  clearance (required, only Kalulu staff can see them). Photos are shrunk on the phone and stored in the database.
- **Proof of delivery:** every delivery (not rides or restaurant pickups) gets a 4-digit PIN that only the customer
  sees. The driver types it in at drop-off. If nobody is there, the driver takes a photo instead, which the customer
  and admins can see. After 5 wrong PINs, only a photo is accepted.
- **Ratings:** after a finished order, customers rate the driver and the restaurant (1-5 stars and a comment);
  drivers and restaurants rate the customer. Averages show on restaurants, drivers and customers.
- **SOS for rides:** passenger and driver have an SOS button during the trip. It alerts all Kalulu admins with
  the location (in-app and push) and offers to call the police (999, change with `KALULU_EMERGENCY_NUMBER`).
  Admins see alerts on the Overview tab and mark them handled.
- **Automatic refunds:** when a paid order is cancelled (or a payment arrives after cancelling), the full amount
  is refunded through Flutterwave right away. Failed refunds are retried every 30 minutes; admins can also press
  "Retry refund" on the order.
- **Push notifications:** see below. Until set up, the app keeps checking every 20 seconds.

### Turning on push notifications (Firebase)

1. Go to https://console.firebase.google.com, create a project (e.g. "kalulu").
2. Add an **Android app** with package name `zm.kalulu.kalulu` and an **iOS app** with your bundle id
   (Xcode > Runner > Signing). You don't need to download the config files.
3. Project settings > General: note the **Web API key**, **Project ID**, **Project number** (sender id) and the
   two **App IDs**. Build the app with them:
   `--dart-define=FIREBASE_API_KEY=... --dart-define=FIREBASE_PROJECT_ID=... --dart-define=FIREBASE_SENDER_ID=...`
   `--dart-define=FIREBASE_ANDROID_APP_ID=... --dart-define=FIREBASE_IOS_APP_ID=...`
4. Project settings > Service accounts > **Generate new private key**. On Render set
   `FIREBASE_PROJECT_ID` and `FIREBASE_CREDENTIALS` (paste the whole JSON file). Keep this file secret.
5. iPhone only: needs a paid Apple Developer account. Create an **APNs key** (developer.apple.com > Keys), upload
   it in Firebase > Project settings > Cloud Messaging, and in Xcode add the **Push Notifications** capability.

## Not built yet (good next steps)

- A driver order history screen (drivers can rate customers only right after a delivery today).
- Clean up unused photos (uploaded but never saved with a menu item or profile).
- Move photos to a storage service (Cloudinary, R2, S3) when the database gets big.

## Project map

```
backend/src/main/java/zm/kalulu/
  core/      PricingCalculator, PayoutCalculator, EarningsCalculator (plain Java, easy to read)
  domain/    database tables (User, Restaurant, MenuItem, Order, DriverProfile, Payment, Payout...)
  repo/      database queries
  service/   business rules (orders, drivers, restaurants, payments, payouts, admin)
  web/       API endpoints the app calls
  config/    settings, security, demo data
app/lib/
  api/       talks to the backend
  screens/   auth, customer, restaurant, driver, admin, common (map picker, notifications)
  widgets/   shared helpers (money format, loaders, payment flow)
```
