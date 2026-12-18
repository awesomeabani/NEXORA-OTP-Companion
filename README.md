# NEXORA Companion

এই সংস্করণ শুধু সংযোগ ও সেটিংস যাচাই করে। SMS, OTP, ফোন নম্বর বা পেয়ার কোড লাগে না। কোনো ব্যক্তিগত টোকেন বা লগইন তথ্য ব্যবহার করবেন না।

## Worker

১. প্যাকেজটি Extract করুন। Node.js 22 বা পরবর্তী সংস্করণসহ PowerShell খুলুন যে ফোল্ডারে wrangler.toml আছে। extension/api.mjs ফাইলটিও একই কাঠামোয় রাখুন।
২. নিজের Cloudflare অ্যাকাউন্টে আগে nexora-suite নামে অন্য Worker থাকলে থামুন। এই কমান্ডগুলো শুধু নতুন পরীক্ষার Worker-এর জন্য। প্রথম deploy-এ secret সেট না হওয়া পর্যন্ত 503 আসবে।

    npx wrangler login
    npx wrangler deploy
    npx wrangler secret put NEXORA_TOKEN

৩. পাসওয়ার্ড ম্যানেজার দিয়ে শুধু এই পরীক্ষার জন্য ৪৮ অক্ষরের random token তৈরি করুন। ইংরেজি অক্ষর, সংখ্যা, _ ও - ব্যবহার করুন। secret prompt-এ দিন। Git, চ্যাট, কমান্ড বা স্ক্রিনশটে রাখবেন না।
৪. URL হবে https://nexora-suite.YOUR-SUBDOMAIN.workers.dev যেখানে YOUR-SUBDOMAIN এর জায়গায় নিজের lowercase সাবডোমেইন বসাবেন। শেষে কোনো API path দেবেন না। দুই ডিভাইসে automatic time চালু রাখুন।

## Android ও Chrome

১. SHA256SUMS.txt মিলিয়ে NEXORA-debug.apk ইনস্টল করুন। নিজের পরীক্ষার ডিভাইস ব্যবহার করুন। এটি debug build। অন্য রান থেকে নেওয়া APK-এর signing key ভিন্ন হতে পারে।
২. Chrome-এ chrome://extensions খুলে Developer mode চালু করে Load unpacked দিয়ে extension ফোল্ডার নির্বাচন করুন। NEXORA আইকনে ক্লিক করুন। শুধু নিজের Worker host-এর অনুমতি দিন।
৩. দুই জায়গাতেই একই URL ও পরীক্ষার টোকেন দিন। Test Connection শুধু পরীক্ষা করে। Verify & Save আবার যাচাই করে সংরক্ষণ ও ফর্ম লুকায়। ⋮ → Unblock Settings দিয়ে সম্পাদনায় ফিরে আসুন। নতুন করে টোকেন লিখতে হবে। ব্যর্থ হলে পুরোনো সেভ অক্ষত থাকে।
৪. অ্যাপ ও ব্রাউজার বন্ধ করে খুলে Test Connection দিয়ে পুনরায় পরীক্ষা করুন। গোপনীয়তার জন্য শেয়ার করা কম্পিউটারে ব্যবহার করবেন না। Unblock Settings একটি UI নিয়ন্ত্রণ। Chrome এ এনক্রিপ্টেড ডেটা ও non-exportable CryptoKey একই স্থানীয় প্রোফাইলে থাকে। প্রোফাইলের নিয়ন্ত্রণ পেলে আক্রমণকারী কী ব্যবহার করতে পারে।

## API ও পরীক্ষা

GET /v1/check ব্যবহার করে ৯০ সেকেন্ডের মধ্যে HMAC-SHA256 challenge ও signed response যাচাই হয়। কোনো তথ্য পরিবর্তনের endpoint নেই। একই proof এই সময়ের মধ্যে পুনরায় পাঠানো সম্ভব। পরীক্ষার বাইরে ব্যবহার করবেন না। হারানো টোকেন বদলাতে আবার secret put করুন।
Node.js 22+ দিয়ে node --test tests/check.mjs চালালে কোনো নেটওয়ার্ক ছাড়াই কাল্পনিক পরীক্ষা হয়। source.zip-এর মধ্যে সম্পূর্ণ প্রজেক্ট আছে।
