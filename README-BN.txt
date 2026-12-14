NEXORA OTP COMPANION — ANDROID 15 SOURCE STARTER

এই ZIP একটি Android Studio Kotlin source starter; এটি APK নয় এবং live-device test করা হয়নি।

ফিচার:
- Android SMS_RECEIVED receiver
- SMS body-তে IVAC না থাকলে ignore
- ঠিক ছয়টি English number-word (zero..nine), underscore/space দিয়ে আলাদা থাকলে numeric OTP conversion
- Worker push endpoint
- offline হলে WorkManager retry
- local SQLite sent-history duplicate guard
- Worker URL, app token, phone, pair code settings

গুরুত্বপূর্ণ সীমাবদ্ধতা:
1. SMS receiver কাজের জন্য Android runtime RECEIVE_SMS permission চাইবে। ব্যবহারকারী অনুমতি না দিলে SMS পড়বে না।
2. Android 15-এ app minimize করলে manifest SMS receiver সাধারণত SMS broadcast পেতে পারে; Force Stop, permission revoke, OEM battery restrictions বা restricted app state-এ নিশ্চয়তা নেই।
3. Google Play-এ SMS permission policy কঠোর; Play distribution-এর আগে policy eligibility/approval প্রয়োজন হতে পারে। Sideload/internal use-এও ব্যবহারকারীর সম্মতি আবশ্যক।
4. বর্তমান Worker source-এর push response {"accepted":true}। Duplicate OTP স্থায়ীভাবে Worker-side-এ আটকানোর জন্য Worker-এ persistent dedupe table/KV key (no TTL) যোগ করা আবশ্যক; শুধু এই Android client local guard যথেষ্ট নয়।
5. Exactly-once network delivery distributed systems-এ কঠিন: server idempotency key/dedupe দরকার। Client-এ sent mark কেবল server success-এর পর হয়।
6. App uses a simple native UI; visual polish/background notification and OEM battery-exemption guide remain to implement.
7. Pair code, phone number and token must match NEXORA extension settings. Never expose the token.
Build:
- Open folder in Android Studio
- Sync Gradle (internet required for dependencies)
- Run on Android 15 device
