const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";
const LEGACY_EMAIL = "kkkbkbjbgvvhbh@gmail.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

async function approveUsers(...uids) {
  const ts = new Date(Date.now() - 10_000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    for (const uid of uids) {
      await db.collection("login_requests").doc(uid).set({
        userId: uid,
        displayName: `User ${uid}`,
        email: `${uid}@example.com`.toLowerCase(),
        emailVerified: true,
        status: "approved",
        reviewedBy: "platform_owner_uid",
        reviewedAt: ts,
        decisionCount: 1,
        requestedAt: ts,
        updatedAt: ts,
      });
    }
  });
}

test("Unauthenticated users cannot read or write any collection and removed admin collections stay locked", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("sham_chats").doc("c1").get());
  await assertFails(unauthDb.collection("sham_statuses").doc("s1").get());
  await assertFails(unauthDb.collection("phone_lookup").doc("abc").get());
  await assertFails(unauthDb.collection("reports").doc("r1").get());
  await assertFails(unauthDb.collection("support_tickets").doc("t1").get());

  // Even a signed-in user matching the legacy email cannot access removed admin/ban/announcement paths or another user's profile
  const legacyEmailDb = testEnv.authenticatedContext("other_uid_999", {
    email: LEGACY_EMAIL,
    email_verified: true,
  }).firestore();
  await assertFails(legacyEmailDb.collection("admins").doc("a1").set({ role: "admin" }));
  await assertFails(legacyEmailDb.collection("banned_users").doc(ALICE_UID).set({ targetUid: ALICE_UID }));
  await assertFails(legacyEmailDb.collection("app_announcements").doc("ann1").set({ title: "x" }));
  await assertFails(legacyEmailDb.collection("users").doc(ALICE_UID).get());
});

test("Authenticated owner manages profile, unverified display phone, contacts, synced_contacts while PII/forging fail", async () => {
  await approveUsers(ALICE_UID, BOB_UID);
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);
  const fakePhoneHash = "a".repeat(64);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "أحمد الشامي",
      email: "ahmad@example.com",
      phoneCountryCode: "+963",
      phoneNumber: "+963991234567",
      phoneVerified: false,
      hideNotificationPreview: false,
      fontFamilyKey: "THULUTH",
      fontScale: 1.0,
      fontWeightLevel: 400,
      preferredModel: "SHAM",
      merchantModeEnabled: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Client cannot forge phoneVerified = true
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      phoneVerified: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Owner contacts & synced_contacts
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("contacts").doc(BOB_UID).set({
      userId: ALICE_UID,
      contactUid: BOB_UID,
      displayName: "بوب",
      source: "contacts_sync",
      createdAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("synced_contacts").doc(fakePhoneHash).set({
      userId: ALICE_UID,
      displayName: "بوب",
      phoneHash: fakePhoneHash,
      matchedUid: BOB_UID,
      matchedDisplayName: "بوب",
      updatedAt: ts,
    })
  );

  // Bob cannot read Alice's synced contacts
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("synced_contacts").doc(fakePhoneHash).get()
  );

  // chat_directory rejects raw email or phoneNumber PII
  await assertFails(
    aliceDb.collection("chat_directory").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "أحمد",
      email: "ahmad@example.com",
      lastSeenVisibility: "all",
      photoVisibility: "all",
      statusVisibility: "all",
      whoCanMessage: "all",
      whoCanAddToGroups: "all",
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("chat_directory").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "أحمد الشامي",
      displayNameLower: "احمد الشامي",
      searchTokens: ["اح", "احم", "احمد"],
      lastSeenVisibility: "all",
      photoVisibility: "all",
      statusVisibility: "all",
      whoCanMessage: "all",
      whoCanAddToGroups: "all",
      whoCanFindMe: "all",
      searchableByName: true,
      searchableByPhone: true,
      searchableByEmail: true,
      updatedAt: ts,
    })
  );

  // Bounded query on chat_directory succeeds; unbounded list fails
  await assertSucceeds(
    bobDb.collection("chat_directory").where("searchTokens", "array-contains", "احمد").limit(15).get()
  );
  await assertFails(bobDb.collection("chat_directory").get());

  // phone_lookup allows exact get, forbids list
  await assertSucceeds(
    aliceDb.collection("phone_lookup").doc(fakePhoneHash).set({
      userId: ALICE_UID,
      displayName: "أحمد الشامي",
      updatedAt: ts,
    })
  );
  await assertSucceeds(bobDb.collection("phone_lookup").doc(fakePhoneHash).get());
  await assertFails(bobDb.collection("phone_lookup").get());
});

test("Sham Chat enforces participant isolation and silent blocking at Firestore level", async () => {
  await approveUsers(ALICE_UID, BOB_UID);
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 4000);
  const chatId = "direct_alice_bob";

  await assertSucceeds(
    aliceDb.collection("sham_chats").doc(chatId).set({
      chatType: "direct",
      title: "أحمد و بوب",
      participantIds: [ALICE_UID, BOB_UID],
      adminIds: [ALICE_UID, BOB_UID],
      directUserA: ALICE_UID,
      directUserB: BOB_UID,
      lastMessageText: "مرحباً",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    bobDb.collection("sham_chats").doc(chatId).collection("messages").doc("m1").set({
      chatId,
      senderId: BOB_UID,
      senderName: "بوب",
      messageType: "text",
      text: "أهلاً أحمد",
      edited: false,
      deletedForEveryone: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice silently blocks Bob
  const blockId = `${ALICE_UID}__${BOB_UID}`;
  await assertSucceeds(
    aliceDb.collection("blocks").doc(blockId).set({
      blockerUid: ALICE_UID,
      blockedUid: BOB_UID,
      blockedName: "بوب",
      createdAt: ts,
    })
  );

  // Blocked user cannot read blocker's block record (silent blocking)
  await assertFails(bobDb.collection("blocks").doc(blockId).get());

  // Bob can no longer send a message in direct chat once blocked
  await assertFails(
    bobDb.collection("sham_chats").doc(chatId).collection("messages").doc("m2").set({
      chatId,
      senderId: BOB_UID,
      senderName: "بوب",
      messageType: "text",
      text: "محاولة إرسال بعد الحظر",
      edited: false,
      deletedForEveryone: false,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Statuses except exclusion and owner-only Support Tickets enforce standalone authorization", async () => {
  await approveUsers(ALICE_UID, BOB_UID);
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 3000);
  const expires = new Date(Date.now() + 86_400_000);

  // Alice excludes Bob explicitly
  await assertSucceeds(
    aliceDb.collection("sham_statuses").doc("st_1").set({
      ownerId: ALICE_UID,
      ownerName: "أحمد",
      statusType: "text",
      caption: "حالة خاصة",
      audienceMode: "except",
      allowedViewerIds: [],
      excludedViewerIds: [BOB_UID],
      viewerIds: [],
      viewerNames: {},
      expiresAt: expires,
      createdAt: ts,
    })
  );
  await assertFails(bobDb.collection("sham_statuses").doc("st_1").get());

  // Alice files a support ticket; Bob cannot view it; Alice can add user reply but never forge fromAdmin=true
  await assertSucceeds(
    aliceDb.collection("support_tickets").doc("tk_1").set({
      trackingCode: "SUP-1001",
      userId: ALICE_UID,
      userName: "أحمد",
      category: "technical",
      subject: "استفسار تقني",
      description: "أحتاج مساعدة في ربط الحساب",
      status: "open",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(bobDb.collection("support_tickets").doc("tk_1").get());

  await assertSucceeds(
    aliceDb.collection("support_tickets").doc("tk_1").collection("replies").doc("rep_1").set({
      ticketId: "tk_1",
      senderId: ALICE_UID,
      senderName: "أحمد",
      fromAdmin: false,
      body: "تحديث إضافي من صاحب التذكرة",
      createdAt: ts,
    })
  );
  await assertFails(
    aliceDb.collection("support_tickets").doc("tk_1").collection("replies").doc("rep_fake").set({
      ticketId: "tk_1",
      senderId: ALICE_UID,
      senderName: "أحمد",
      fromAdmin: true,
      body: "محاولة انتحال رد إداري",
      createdAt: ts,
    })
  );
});

test("Account management: username uniqueness, duplicate lookup hijack prevention, email verified claim & session epoch", async () => {
  await approveUsers(ALICE_UID, BOB_UID);
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "ahmad@example.com",
    email_verified: true,
  }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    email: "bob@example.com",
    email_verified: true,
  }).firestore();
  const ts = new Date(Date.now() - 4000);
  const usernameHash = "b".repeat(64);
  const emailHash = "c".repeat(64);

  // Alice creates Google-authenticated profile with verified email + unique username + minSessionEpoch
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "أحمد الشامي",
      username: "Ahmad_Sham",
      usernameLower: "ahmad_sham",
      email: "ahmad@example.com",
      emailVerified: true,
      minSessionEpoch: 1,
      hideNotificationPreview: false,
      fontFamilyKey: "THULUTH",
      fontScale: 1.0,
      fontWeightLevel: 400,
      preferredModel: "SHAM",
      merchantModeEnabled: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice claims username and email locks
  await assertSucceeds(
    aliceDb.collection("username_lookup").doc(usernameHash).set({
      userId: ALICE_UID,
      usernameLower: "ahmad_sham",
      displayName: "أحمد الشامي",
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("email_lookup").doc(emailHash).set({
      userId: ALICE_UID,
      displayName: "أحمد الشامي",
      updatedAt: ts,
    })
  );

  // Bob CANNOT hijack or overwrite Alice's username or email lookup entries
  await assertFails(
    bobDb.collection("username_lookup").doc(usernameHash).set({
      userId: BOB_UID,
      usernameLower: "ahmad_sham",
      displayName: "سارق",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    bobDb.collection("email_lookup").doc(emailHash).set({
      userId: BOB_UID,
      displayName: "سارق",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(bobDb.collection("username_lookup").get()); // list disabled

  // Bob cannot modify Alice's user document and Alice cannot forge phoneVerified
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "مخترق",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      phoneNumber: "+963990000000",
      phoneVerified: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Alice can bump minSessionEpoch to sign out other devices
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      minSessionEpoch: 2,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Invalid username characters rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      username: "bad name!",
      usernameLower: "bad name!",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Sham Chat allows location messageType for unblocked participants", async () => {
  await approveUsers(ALICE_UID, BOB_UID);
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 4000);
  const chatId = "direct_loc_test";

  await assertSucceeds(
    aliceDb.collection("sham_chats").doc(chatId).set({
      chatType: "direct",
      title: "محادثة مواقع",
      participantIds: [ALICE_UID, BOB_UID],
      adminIds: [ALICE_UID, BOB_UID],
      directUserA: ALICE_UID,
      directUserB: BOB_UID,
      lastMessageText: "📍 دمشق",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("sham_chats").doc(chatId).collection("messages").doc("loc_1").set({
      chatId,
      senderId: ALICE_UID,
      senderName: "أحمد",
      messageType: "location",
      text: "ساحة الأمويين",
      mediaData: "33.513807,36.276528",
      mediaName: "ساحة الأمويين",
      edited: false,
      deletedForEveryone: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("Zero-trust Admin Panel enforces moderation, ban restrictions, announcements, and rejects self-promotion", async () => {
  const ADMIN_UID = "verified_admin_uid";
  const ts = new Date(Date.now() - 5000);

  const DOC_ADMIN_UID = "doc_only_admin_uid";
  await approveUsers(ADMIN_UID, DOC_ADMIN_UID, ALICE_UID, BOB_UID);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("admins").doc(ADMIN_UID).set({ role: "admin", grantedAt: ts });
    await ctx.firestore().collection("admins").doc(DOC_ADMIN_UID).set({ role: "admin", grantedAt: ts });
  });

  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { admin: true }).firestore();
  const docAdminDb = testEnv.authenticatedContext(DOC_ADMIN_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Normal user CANNOT self-promote or list admins; both claim-based and doc-only admins can verify /admins/{uid}
  await assertFails(aliceDb.collection("admins").doc(ALICE_UID).set({ role: "admin" }));
  await assertFails(aliceDb.collection("admins").get());
  await assertSucceeds(adminDb.collection("admins").doc(ADMIN_UID).get());
  await assertSucceeds(docAdminDb.collection("admins").doc(DOC_ADMIN_UID).get());
  await assertSucceeds(
    docAdminDb.collection("app_announcements").doc("ann_doc_admin").set({
      title: "إعلان من مشرف قاعدة البيانات",
      body: "تأكيد عمل /admins/{uid}",
      severity: "info",
      active: true,
      createdBy: DOC_ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice files a report and support ticket
  await assertSucceeds(
    aliceDb.collection("reports").doc("rep_admin_1").set({
      trackingCode: "RPT-901",
      reporterId: ALICE_UID,
      reporterName: "أحمد",
      targetType: "user",
      targetId: BOB_UID,
      category: "abuse",
      description: "سلوك مسيء في الدردشة",
      status: "pending",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("support_tickets").doc("tk_admin_1").set({
      trackingCode: "SUP-901",
      userId: ALICE_UID,
      userName: "أحمد",
      category: "technical",
      subject: "مشكلة خرائط",
      description: "تفاصيل المشكلة",
      status: "open",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob cannot inspect Alice's report or moderate it
  await assertFails(bobDb.collection("reports").doc("rep_admin_1").get());
  await assertFails(
    bobDb.collection("reports").doc("rep_admin_1").update({
      status: "resolved",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Verified admin CAN moderate report and answer support ticket
  await assertSucceeds(
    adminDb.collection("reports").doc("rep_admin_1").update({
      status: "resolved",
      adminNote: "تمت مراجعة البلاغ واتخاذ الإجراء",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    adminDb.collection("support_tickets").doc("tk_admin_1").collection("replies").doc("adm_rep_1").set({
      ticketId: "tk_admin_1",
      senderId: ADMIN_UID,
      senderName: "إدارة Sham AI",
      fromAdmin: true,
      body: "تم حل المشكلة.",
      createdAt: ts,
    })
  );
  await assertSucceeds(
    adminDb.collection("support_tickets").doc("tk_admin_1").update({
      status: "answered",
      lastReplyPreview: "تم حل المشكلة.",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Admin publishes announcement; signed-in user reads it; non-admin cannot write/delete announcements
  await assertSucceeds(
    adminDb.collection("app_announcements").doc("ann_live_1").set({
      title: "تحديث Sham AI",
      body: "تم تفعيل خرائط شام الجديدة",
      severity: "info",
      active: true,
      createdBy: ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(aliceDb.collection("app_announcements").doc("ann_live_1").get());
  await assertFails(
    aliceDb.collection("app_announcements").doc("ann_fake").set({
      title: "مزيف",
      body: "محتوى",
      severity: "info",
      active: true,
      createdBy: ALICE_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Admin bans Bob -> Bob can read his own ban record, Alice cannot read banned_users, Bob cannot create statuses or chats
  await assertSucceeds(
    adminDb.collection("banned_users").doc(BOB_UID).set({
      targetUid: BOB_UID,
      displayName: "بوب",
      reason: "إساءة متكررة",
      bannedBy: ADMIN_UID,
      createdAt: ts,
    })
  );
  await assertSucceeds(bobDb.collection("banned_users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("banned_users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("banned_users").get());
  await assertFails(
    bobDb.collection("sham_statuses").doc("st_banned_bob").set({
      ownerId: BOB_UID,
      ownerName: "بوب",
      statusType: "text",
      caption: "محاولة نشر بعد الحظر",
      audienceMode: "all",
      viewerIds: [],
      expiresAt: new Date(Date.now() + 86_400_000),
      createdAt: ts,
    })
  );
});

test("Platform Owner (jaavv131@gmail.com) vs Moderator RBAC, verification queue, settings, and immutable audit logs", async () => {
  const OWNER_UID = "platform_owner_uid";
  const OWNER_EMAIL = "jaavv131@gmail.com";
  const MOD_UID = "moderator_uid_77";
  const ts = new Date(Date.now() - 5000);
  await approveUsers(MOD_UID, ALICE_UID, BOB_UID);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(OWNER_UID).set({
      userId: OWNER_UID,
      displayName: "مالك شام",
      email: OWNER_EMAIL,
      emailVerified: true,
      platformOwner: true,
      fontFamilyKey: "THULUTH",
      fontScale: 1.0,
      fontWeightLevel: 400,
      preferredModel: "SHAM",
      merchantModeEnabled: false,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "أحمد",
      fontFamilyKey: "THULUTH",
      fontScale: 1.0,
      fontWeightLevel: 400,
      preferredModel: "SHAM",
      merchantModeEnabled: false,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("admins").doc(MOD_UID).set({ role: "moderator", grantedAt: ts });
    await db.collection("user_projects_index").doc("proj_alice_1").set({
      ownerUid: ALICE_UID,
      title: "مشروع خاص",
      projectType: "coding",
      updatedAt: ts,
    });
  });

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true }).firestore();
  const unverifiedOwnerDb = testEnv.authenticatedContext("fake_owner", { email: OWNER_EMAIL, email_verified: false }).firestore();
  const modDb = testEnv.authenticatedContext(MOD_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Unauthenticated denied on all new collections
  await assertFails(unauthDb.collection("platform_settings").doc("global").get());
  await assertFails(unauthDb.collection("verification_requests").doc("v1").get());
  await assertFails(unauthDb.collection("admin_audit_logs").doc("l1").get());
  await assertFails(unauthDb.collection("social_posts").doc("p1").get());
  await assertFails(unauthDb.collection("follows").doc("f1").get());
  await assertFails(unauthDb.collection("user_projects_index").doc("proj_alice_1").get());

  // Unverified email matching owner is NOT platform owner
  await assertFails(unverifiedOwnerDb.collection("platform_settings").doc("global").set({ maintenanceMode: true }));
  await assertFails(unverifiedOwnerDb.collection("admins").get());
  await assertFails(unverifiedOwnerDb.collection("users").doc(ALICE_UID).update({ verified: true }));

  // Owner can manage moderators, grant/revoke blue badge, toggle platform settings, and inspect synced projects
  await assertSucceeds(ownerDb.collection("admins").doc(BOB_UID).set({ role: "moderator", displayName: "بوب", grantedBy: OWNER_UID, grantedAt: ts }));
  await assertSucceeds(ownerDb.collection("admins").doc(BOB_UID).delete());
  await assertSucceeds(ownerDb.collection("platform_settings").doc("global").set({ perkFlags: { profile_badge: true }, maintenanceMode: false, verificationRequestsEnabled: true, updatedBy: OWNER_UID, updatedAt: ts }));
  await assertSucceeds(aliceDb.collection("platform_settings").doc("global").get());
  await assertFails(aliceDb.collection("platform_settings").get());
  await assertSucceeds(ownerDb.collection("user_projects_index").doc("proj_alice_1").get());

  // Moderator CANNOT ban owner, edit admins, grant badge, edit settings, or read private projects
  await assertFails(modDb.collection("banned_users").doc(OWNER_UID).set({
    targetUid: OWNER_UID, displayName: "مالك شام", reason: "محاولة", bannedBy: MOD_UID, createdAt: ts,
  }));
  await assertFails(modDb.collection("admins").doc(BOB_UID).set({ role: "moderator" }));
  await assertFails(modDb.collection("admins").doc(MOD_UID).update({ role: "owner" }));
  await assertFails(modDb.collection("users").doc(ALICE_UID).update({ verified: true, verifiedMethod: "owner_direct", updatedAt: ts }));
  await assertFails(modDb.collection("platform_settings").doc("global").set({ maintenanceMode: true }));
  await assertFails(modDb.collection("user_projects_index").doc("proj_alice_1").get());

  // Normal user CANNOT self-verify or submit gallery verification request
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).update({ verified: true, updatedAt: new Date(Date.now() - 1000) }));
  await assertFails(aliceDb.collection("verification_requests").doc("ver_bad").set({
    userId: ALICE_UID, status: "pending", captureSource: "gallery", selfieBase64: "abc",
  }));

  // Live-camera verification request is visible ONLY to submitter and Owner (NOT Bob, NOT Moderator)
  await assertSucceeds(aliceDb.collection("verification_requests").doc("ver_ok").set({
    userId: ALICE_UID, status: "pending", captureSource: "live_camera", selfieBase64: "iVBORw0KGgo=",
  }));
  await assertSucceeds(aliceDb.collection("verification_requests").doc("ver_ok").get());
  await assertSucceeds(ownerDb.collection("verification_requests").doc("ver_ok").get());
  await assertFails(bobDb.collection("verification_requests").doc("ver_ok").get());
  await assertFails(modDb.collection("verification_requests").doc("ver_ok").get());
  await assertFails(modDb.collection("verification_requests").doc("ver_ok").update({ status: "approved" }));
  await assertSucceeds(ownerDb.collection("verification_requests").doc("ver_ok").update({ status: "approved", reviewedBy: OWNER_UID }));

  // Owner grants badge -> Alice can save verified_profile/config; unverified Bob cannot
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("verified_profile").doc("config").set({ extendedBio: "test" }));
  await assertSucceeds(ownerDb.collection("users").doc(ALICE_UID).update({ verified: true, verifiedMethod: "owner_direct", prioritySupport: true, updatedAt: new Date(Date.now() - 1000) }));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("verified_profile").doc("config").set({ extendedBio: "موثّق" }));
  await assertFails(bobDb.collection("users").doc(BOB_UID).collection("verified_profile").doc("config").set({ extendedBio: "غير موثّق" }));

  // Audit logs are append-only and immutable
  await assertSucceeds(ownerDb.collection("admin_audit_logs").doc("log_1").set({ actorUid: OWNER_UID, actorRole: "owner", action: "grant_blue_badge_direct", targetUid: ALICE_UID }));
  await assertSucceeds(modDb.collection("admin_audit_logs").doc("log_2").set({ actorUid: MOD_UID, actorRole: "moderator", action: "delete_social_post" }));
  await assertSucceeds(ownerDb.collection("admin_audit_logs").doc("log_2").get());
  await assertFails(modDb.collection("admin_audit_logs").doc("log_1").get());
  await assertFails(ownerDb.collection("admin_audit_logs").doc("log_1").update({ action: "tampered" }));
  await assertFails(ownerDb.collection("admin_audit_logs").doc("log_1").delete());
  await assertFails(aliceDb.collection("admin_audit_logs").doc("log_fake").set({ actorUid: ALICE_UID, action: "fake" }));
});

test("Social network enforces post visibility, verified-badge anti-spoofing, follows, and social_post reports", async () => {
  const OWNER_UID = "platform_owner_uid";
  const OWNER_EMAIL = "jaavv131@gmail.com";
  const ts = new Date(Date.now() - 5000);
  await approveUsers(ALICE_UID, BOB_UID);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID, displayName: "أحمد", verified: true, fontFamilyKey: "THULUTH",
      fontScale: 1.0, fontWeightLevel: 400, preferredModel: "SHAM", merchantModeEnabled: false, createdAt: ts, updatedAt: ts,
    });
    await db.collection("users").doc(BOB_UID).set({
      userId: BOB_UID, displayName: "بوب", verified: false, fontFamilyKey: "THULUTH",
      fontScale: 1.0, fontWeightLevel: 400, preferredModel: "SHAM", merchantModeEnabled: false, createdAt: ts, updatedAt: ts,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true }).firestore();

  // Unverified Bob cannot spoof authorVerified=true or pinned=true
  await assertFails(bobDb.collection("social_posts").doc("p_spoof").set({
    authorId: BOB_UID, visibility: "public", text: "مزيف", authorVerified: true, pinned: false,
  }));
  await assertFails(bobDb.collection("social_posts").doc("p_pin_spoof").set({
    authorId: BOB_UID, visibility: "public", text: "مزيف", authorVerified: false, pinned: true,
  }));

  // Verified Alice creates public, followers-only, and private posts
  await assertSucceeds(aliceDb.collection("social_posts").doc("p_pub").set({
    authorId: ALICE_UID, visibility: "public", text: "منشور عام", authorVerified: true, pinned: true,
  }));
  await assertSucceeds(aliceDb.collection("social_posts").doc("p_fol").set({
    authorId: ALICE_UID, visibility: "followers", text: "للمتابعين فقط", authorVerified: true, pinned: false,
  }));
  await assertSucceeds(aliceDb.collection("social_posts").doc("p_priv").set({
    authorId: ALICE_UID, visibility: "private", text: "خاص", authorVerified: true, pinned: false,
  }));

  // Bob sees public, NOT followers (before follow) or private
  await assertSucceeds(bobDb.collection("social_posts").doc("p_pub").get());
  await assertFails(bobDb.collection("social_posts").doc("p_fol").get());
  await assertFails(bobDb.collection("social_posts").doc("p_priv").get());

  // Bob sends pending follow -> still blocked; Alice accepts -> Bob can read followers post
  const followId = `${BOB_UID}__${ALICE_UID}`;
  await assertSucceeds(bobDb.collection("follows").doc(followId).set({
    followerUid: BOB_UID, targetUid: ALICE_UID, status: "pending",
  }));
  await assertFails(bobDb.collection("social_posts").doc("p_fol").get());
  await assertSucceeds(aliceDb.collection("follows").doc(followId).update({ status: "accepted", updatedAt: ts }));
  await assertSucceeds(bobDb.collection("social_posts").doc("p_fol").get());
  await assertFails(bobDb.collection("social_posts").doc("p_priv").get());

  // Platform owner can inspect private post
  await assertSucceeds(ownerDb.collection("social_posts").doc("p_priv").get());

  // Bob can report a social_post using /reports collection
  await assertSucceeds(bobDb.collection("reports").doc("rep_social_1").set({
    trackingCode: "RPT-SOC123",
    reporterId: BOB_UID,
    reporterName: "بوب",
    targetType: "social_post",
    targetId: "p_pub",
    category: "social_post",
    description: "محتوى مخالف للشروط",
    status: "pending",
    createdAt: ts,
    updatedAt: ts,
  }));
});

test("Stories, highlights, reels, viewsCount +1, profile bio/links, and owner social/regular flags", async () => {
  const OWNER_UID = "platform_owner_uid";
  const OWNER_EMAIL = "jaavv131@gmail.com";
  const ts = new Date(Date.now() - 5000);
  await approveUsers(ALICE_UID, BOB_UID);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "أليس",
      verified: true,
      fontFamilyKey: "THULUTH",
      fontScale: 1.0,
      fontWeightLevel: 400,
      preferredModel: "SHAM",
      merchantModeEnabled: false,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("social_posts").doc("p_pub_v").set({
      authorId: ALICE_UID, visibility: "public", text: "عام", viewsCount: 2,
    });
    await db.collection("social_posts").doc("p_priv_v").set({
      authorId: ALICE_UID, visibility: "private", text: "خاص", viewsCount: 0,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true }).firestore();

  // Owner updates bio/links on own user profile; cannot spoof verified
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).update({
    bio: "مصممة محتوى #شام", links: ["https://example.com"], updatedAt: ts,
  }));

  // viewsCount +1 allowed on public post, +2 rejected, private post rejected
  await assertSucceeds(bobDb.collection("social_posts").doc("p_pub_v").update({ viewsCount: 3 }));
  await assertFails(bobDb.collection("social_posts").doc("p_pub_v").update({ viewsCount: 5 }));
  await assertFails(bobDb.collection("social_posts").doc("p_priv_v").update({ viewsCount: 1 }));

  // Stories: create, viewer reaction, unverified spoof blocked, owner delete
  const futureExp = new Date(Date.now() + 24 * 60 * 60 * 1000);
  await assertFails(bobDb.collection("social_stories").doc("st_spoof").set({
    authorId: BOB_UID, visibility: "public", caption: "مزيف", authorVerified: true, expiresAt: futureExp,
  }));
  await assertSucceeds(aliceDb.collection("social_stories").doc("st_1").set({
    authorId: ALICE_UID, visibility: "public", caption: "قصتي اليوم", authorVerified: true,
    viewerIds: [], reactions: {}, expiresAt: futureExp,
  }));
  await assertSucceeds(bobDb.collection("social_stories").doc("st_1").update({
    viewerIds: [BOB_UID], reactions: { [BOB_UID]: "🔥" },
  }));
  await assertFails(bobDb.collection("social_stories").doc("st_1").update({ caption: "معدل" }));
  await assertFails(bobDb.collection("social_stories").doc("st_1").delete());

  // Highlights: owner write, others read only
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("highlights").doc("hl_1").set({
    ownerId: ALICE_UID, title: "أعمالي", coverEmoji: "✦", storyIds: ["st_1"],
  }));
  await assertSucceeds(bobDb.collection("users").doc(ALICE_UID).collection("highlights").doc("hl_1").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("highlights").doc("hl_2").set({
    ownerId: ALICE_UID, title: "مزيف",
  }));

  // Reels: create, viewsCount +1, like, comment, report
  await assertSucceeds(aliceDb.collection("social_reels").doc("rl_1").set({
    authorId: ALICE_UID, visibility: "public", caption: "ريل جديد #مونتاج", authorVerified: true, viewsCount: 0,
  }));
  await assertSucceeds(bobDb.collection("social_reels").doc("rl_1").update({ viewsCount: 1 }));
  await assertFails(bobDb.collection("social_reels").doc("rl_1").update({ viewsCount: 9 }));
  await assertSucceeds(bobDb.collection("social_reels").doc("rl_1").collection("likes").doc(BOB_UID).set({ userId: BOB_UID }));
  await assertSucceeds(bobDb.collection("social_reels").doc("rl_1").collection("comments").doc("rc_1").set({
    postId: "rl_1", authorId: BOB_UID, authorName: "بوب", text: "رائع!", authorVerified: false,
  }));
  await assertSucceeds(bobDb.collection("reports").doc("rep_reel_1").set({
    trackingCode: "RPT-RL001", reporterId: BOB_UID, reporterName: "بوب",
    targetType: "reel", targetId: "rl_1", category: "reel",
    description: "بلاغ تجريبي على ريل", status: "pending", createdAt: ts, updatedAt: ts,
  }));
  await assertSucceeds(bobDb.collection("reports").doc("rep_story_1").set({
    trackingCode: "RPT-ST001", reporterId: BOB_UID, reporterName: "بوب",
    targetType: "story", targetId: "st_1", category: "story",
    description: "بلاغ تجريبي على قصة", status: "pending", createdAt: ts, updatedAt: ts,
  }));

  // Platform owner can update socialFlags & regularFlags; non-owner rejected
  await assertSucceeds(ownerDb.collection("platform_settings").doc("global").set({
    socialFlags: { reels: true, stories: false },
    regularFlags: { bio_edit: true },
    updatedBy: OWNER_UID,
    updatedAt: ts,
  }, { merge: true }));
  await assertFails(aliceDb.collection("platform_settings").doc("global").set({
    socialFlags: { reels: false },
  }, { merge: true }));
  await assertSucceeds(ownerDb.collection("social_stories").doc("st_1").delete());
});

test("Website linking codes enforce SHA-256 keys, TTL, single-use replay block, revocation, and explicit cross-account consent", async () => {
  await approveUsers(ALICE_UID, BOB_UID);
  const crypto = require("node:crypto");
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = Date.now();
  const pastTs = new Date(now - 5000);
  const validExp = new Date(now + 10 * 60 * 1000);
  const tooLongExp = new Date(now + 30 * 60 * 1000);

  const hash1 = crypto.createHash("sha256").update("SHAM-23456-789AB-CDEFG").digest("hex");
  const hash2 = crypto.createHash("sha256").update("SHAM-HJKLM-NPQRS-TUVWX").digest("hex");
  const hash3 = crypto.createHash("sha256").update("SHAM-YZ234-56789-ABCDE").digest("hex");
  const hashExpired = crypto.createHash("sha256").update("SHAM-FGHIJ-KLMNP-QRSTU").digest("hex");

  // Unauthenticated denied
  await assertFails(unauthDb.collection("web_link_codes").doc(hash1).get());
  await assertFails(unauthDb.collection("web_link_codes").limit(5).get());

  // Invalid docId (non-SHA256) or oversized TTL or PII/plaintext/ghost field denied
  await assertFails(aliceDb.collection("web_link_codes").doc("SHAM-PLAIN").set({
    ownerUid: ALICE_UID, ownerDisplayName: "Alice", codeHash: "SHAM-PLAIN",
    status: "pending", requiresConsent: false, createdAt: pastTs, expiresAt: validExp,
  }));
  await assertFails(aliceDb.collection("web_link_codes").doc(hash1).set({
    ownerUid: ALICE_UID, ownerDisplayName: "Alice", codeHash: hash1,
    status: "pending", requiresConsent: false, createdAt: pastTs, expiresAt: tooLongExp,
  }));
  await assertFails(aliceDb.collection("web_link_codes").doc(hash1).set({
    ownerUid: ALICE_UID, ownerDisplayName: "Alice", ownerEmail: "a@b.com", codeHash: hash1,
    status: "pending", requiresConsent: false, createdAt: pastTs, expiresAt: validExp,
  }));
  await assertFails(aliceDb.collection("web_link_codes").doc(hash1).set({
    ownerUid: ALICE_UID, ownerDisplayName: "Alice", plaintextCode: "SHAM-23456-789AB-CDEFG", codeHash: hash1,
    status: "pending", requiresConsent: false, createdAt: pastTs, expiresAt: validExp,
  }));
  await assertFails(aliceDb.collection("web_link_codes").doc(hash1).set({
    ownerUid: ALICE_UID, ownerDisplayName: "Alice", codeHash: hash1,
    status: "pending", requiresConsent: false, createdAt: pastTs, expiresAt: validExp, ghost: true,
  }));

  // Valid create by Alice
  await assertSucceeds(aliceDb.collection("web_link_codes").doc(hash1).set({
    ownerUid: ALICE_UID, ownerDisplayName: "Alice", codeHash: hash1,
    status: "pending", requiresConsent: false, createdAt: pastTs, expiresAt: validExp, updatedAt: pastTs,
  }));

  // Owner bounded list allowed; unbounded list or Bob listing denied
  await assertSucceeds(aliceDb.collection("web_link_codes").where("ownerUid", "==", ALICE_UID).limit(10).get());
  await assertFails(aliceDb.collection("web_link_codes").limit(10).get());
  await assertFails(bobDb.collection("web_link_codes").where("ownerUid", "==", ALICE_UID).limit(10).get());

  // Same-account immediate redemption: pending -> consumed
  await assertSucceeds(aliceDb.collection("web_link_codes").doc(hash1).update({
    status: "consumed",
    claimedByUid: ALICE_UID,
    claimedDisplayName: "Alice Web",
    claimedDeviceLabel: "متصفح Windows",
    consumedAt: new Date(Date.now() - 2000),
    updatedAt: new Date(Date.now() - 2000),
  }));

  // Replay & delete blocked once consumed
  await assertFails(aliceDb.collection("web_link_codes").doc(hash1).update({ status: "pending", updatedAt: pastTs }));
  await assertFails(bobDb.collection("web_link_codes").doc(hash1).update({
    status: "awaiting_consent", requiresConsent: true, claimedByUid: BOB_UID, updatedAt: pastTs,
  }));
  await assertFails(aliceDb.collection("web_link_codes").doc(hash1).delete());

  // Different-account flow: Bob CANNOT skip consent to set consumed directly
  await assertSucceeds(aliceDb.collection("web_link_codes").doc(hash2).set({
    ownerUid: ALICE_UID, ownerDisplayName: "Alice", codeHash: hash2,
    status: "pending", requiresConsent: false, createdAt: pastTs, expiresAt: validExp, updatedAt: pastTs,
  }));
  await assertFails(bobDb.collection("web_link_codes").doc(hash2).update({
    status: "consumed", claimedByUid: BOB_UID, consumedAt: pastTs, updatedAt: pastTs,
  }));
  // Bob can request consent (pending -> awaiting_consent)
  await assertSucceeds(bobDb.collection("web_link_codes").doc(hash2).update({
    status: "awaiting_consent",
    requiresConsent: true,
    claimedByUid: BOB_UID,
    claimedDisplayName: "Bob",
    claimedDeviceLabel: "متصفح Android",
    updatedAt: pastTs,
  }));
  // Bob cannot self-approve; Alice approves awaiting_consent -> consumed
  await assertFails(bobDb.collection("web_link_codes").doc(hash2).update({
    status: "consumed", consumedAt: pastTs, updatedAt: pastTs,
  }));
  await assertSucceeds(aliceDb.collection("web_link_codes").doc(hash2).update({
    status: "consumed", consumedAt: pastTs, updatedAt: pastTs,
  }));

  // Owner revocation blocks subsequent redemption
  await assertSucceeds(aliceDb.collection("web_link_codes").doc(hash3).set({
    ownerUid: ALICE_UID, ownerDisplayName: "Alice", codeHash: hash3,
    status: "pending", requiresConsent: false, createdAt: pastTs, expiresAt: validExp, updatedAt: pastTs,
  }));
  await assertSucceeds(aliceDb.collection("web_link_codes").doc(hash3).update({
    status: "revoked", updatedAt: pastTs,
  }));
  await assertFails(bobDb.collection("web_link_codes").doc(hash3).update({
    status: "awaiting_consent", requiresConsent: true, claimedByUid: BOB_UID, updatedAt: pastTs,
  }));

  // Expired code seeded directly: Bob cannot read or redeem
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("web_link_codes").doc(hashExpired).set({
      ownerUid: ALICE_UID, ownerDisplayName: "Alice", codeHash: hashExpired,
      status: "pending", requiresConsent: false,
      createdAt: new Date(now - 20 * 60 * 1000),
      expiresAt: new Date(now - 5 * 60 * 1000),
    });
  });
  await assertFails(bobDb.collection("web_link_codes").doc(hashExpired).get());
  await assertFails(bobDb.collection("web_link_codes").doc(hashExpired).update({
    status: "awaiting_consent", requiresConsent: true, claimedByUid: BOB_UID, updatedAt: pastTs,
  }));
});

test("linked_web_sessions, ai_memory, and synced_favorites enforce strict owner-only isolation and validation", async () => {
  await approveUsers(ALICE_UID, BOB_UID);
  const crypto = require("node:crypto");
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);
  const codeHash = crypto.createHash("sha256").update("SHAM-23456-789AB-CDEFG").digest("hex");

  // linked_web_sessions
  const sessRef = aliceDb.collection("users").doc(ALICE_UID).collection("linked_web_sessions").doc("web_sess_1");
  await assertSucceeds(sessRef.set({
    userId: ALICE_UID, sessionId: "web_sess_1", linkedUid: ALICE_UID,
    linkedDisplayName: "Alice Web", deviceLabel: "متصفح Windows", codeHash,
    status: "active", sameAccount: true, linkedAt: ts, lastSyncAt: ts,
  }));
  await assertSucceeds(sessRef.update({ lastSyncAt: new Date(Date.now() - 1000) }));
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("linked_web_sessions").doc("web_sess_1").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("linked_web_sessions").doc("web_sess_1").delete());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("linked_web_sessions").doc("web_sess_1").get());
  await assertSucceeds(sessRef.delete());

  // ai_memory
  const memRef = aliceDb.collection("users").doc(ALICE_UID).collection("ai_memory").doc("mem_1");
  await assertSucceeds(memRef.set({
    userId: ALICE_UID, memoryKey: "الأسلوب", summary: "أفضل اللون الأسود والأخضر النيون",
    category: "preference", source: "app", createdAt: ts, updatedAt: ts,
  }));
  await assertSucceeds(memRef.update({ summary: "أفضل التصميم الداكن النيون", updatedAt: new Date(Date.now() - 1000) }));
  await assertFails(memRef.update({ source: "invalid_source", updatedAt: ts }));
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("ai_memory").doc("mem_1").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("ai_memory").doc("mem_2").set({
    userId: ALICE_UID, memoryKey: "x", summary: "y", category: "c", source: "web", createdAt: ts, updatedAt: ts,
  }));
  await assertSucceeds(memRef.delete());

  // synced_favorites
  const favRef = aliceDb.collection("users").doc(ALICE_UID).collection("synced_favorites").doc("fonts");
  await assertSucceeds(favRef.set({
    userId: ALICE_UID, itemType: "fonts", itemIds: ["almarai", "changa"], updatedAt: ts,
  }));
  await assertFails(aliceDb.collection("users").doc(ALICE_UID).collection("synced_favorites").doc("unknown_type").set({
    userId: ALICE_UID, itemType: "unknown_type", itemIds: [], updatedAt: ts,
  }));
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("synced_favorites").doc("fonts").get());
  await assertSucceeds(favRef.delete());
});

test("Admin Login Approval System enforces owner-only review, blocks unapproved/rejected/revoked users, prevents bypass, and preserves user data", async () => {
  const OWNER_UID = "platform_owner_uid";
  const OWNER_EMAIL = "jaavv131@gmail.com";
  const MOD_UID = "moderator_uid_99";
  const USER1_UID = "pending_user_1";
  const USER2_UID = "rejected_user_2";
  const ts = new Date(Date.now() - 5000);
  const ts2 = new Date(Date.now() - 2000);

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, { email: OWNER_EMAIL, email_verified: true }).firestore();
  const unverifiedOwnerDb = testEnv.authenticatedContext("fake_owner_uid", { email: OWNER_EMAIL, email_verified: false }).firestore();
  const modDb = testEnv.authenticatedContext(MOD_UID, { email: "mod@example.com", email_verified: true }).firestore();
  const user1Db = testEnv.authenticatedContext(USER1_UID, { email: "User1@Example.com", email_verified: true }).firestore();
  const user2Db = testEnv.authenticatedContext(USER2_UID, { email: "user2@example.com", email_verified: true }).firestore();
  const unverifiedUserDb = testEnv.authenticatedContext("unv_user_3", { email: "unv@example.com", email_verified: false }).firestore();

  // Seed moderator doc and approve moderator initially
  await approveUsers(MOD_UID);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("admins").doc(MOD_UID).set({ role: "moderator", grantedAt: ts });
    await ctx.firestore().collection("app_announcements").doc("ann_welcome").set({
      title: "مرحباً",
      body: "إعلان تجريبي",
      severity: "info",
      active: true,
      createdBy: OWNER_UID,
      createdAt: ts,
      updatedAt: ts,
    });
    await ctx.firestore().collection("platform_settings").doc("global").set({ maintenanceMode: false });
  });

  // 1. Unauthenticated denied everywhere on login_requests
  await assertFails(unauthDb.collection("login_requests").doc(USER1_UID).get());
  await assertFails(unauthDb.collection("login_requests").limit(10).get());
  await assertFails(unauthDb.collection("login_requests").doc(USER1_UID).set({
    userId: USER1_UID, displayName: "x", email: "user1@example.com", emailVerified: true, status: "pending", requestedAt: ts, updatedAt: ts,
  }));

  // 2. Unapproved user is blocked from all protected collections
  const sampleProfile = (uid) => ({
    userId: uid,
    displayName: "مستخدم جديد",
    fontFamilyKey: "THULUTH",
    fontScale: 1.0,
    fontWeightLevel: 400,
    preferredModel: "SHAM",
    merchantModeEnabled: false,
    createdAt: ts,
    updatedAt: ts,
  });
  await assertFails(user1Db.collection("users").doc(USER1_UID).get());
  await assertFails(user1Db.collection("users").doc(USER1_UID).set(sampleProfile(USER1_UID)));
  await assertFails(user1Db.collection("app_announcements").doc("ann_welcome").get());
  await assertFails(user1Db.collection("platform_settings").doc("global").get());
  await assertFails(user1Db.collection("chat_directory").limit(5).get());
  await assertFails(user1Db.collection("reports").doc("rep_unapproved").set({
    reporterId: USER1_UID, reporterName: "x", trackingCode: "R-1234", targetType: "app_bug", targetId: "1",
    category: "bug", description: "test bug", status: "pending", createdAt: ts, updatedAt: ts,
  }));

  // 3. Unapproved user can read their own non-existent login_request
  const missingSnap = await assertSucceeds(user1Db.collection("login_requests").doc(USER1_UID).get());
  if (missingSnap.exists) throw new Error("Expected non-existent doc");

  // 4. Invalid/forged login_request creations are rejected
  await assertFails(user1Db.collection("login_requests").doc(USER1_UID).set({
    userId: USER1_UID, displayName: "سالم", email: "user1@example.com", emailVerified: true, status: "approved", requestedAt: ts, updatedAt: ts,
  }));
  await assertFails(user1Db.collection("login_requests").doc(USER1_UID).set({
    userId: USER1_UID, displayName: "سالم", email: "spoofed@example.com", emailVerified: true, status: "pending", requestedAt: ts, updatedAt: ts,
  }));
  await assertFails(unverifiedUserDb.collection("login_requests").doc("unv_user_3").set({
    userId: "unv_user_3", displayName: "سالم", email: "unv@example.com", emailVerified: true, status: "pending", requestedAt: ts, updatedAt: ts,
  }));
  await assertFails(user1Db.collection("login_requests").doc(USER1_UID).set({
    userId: USER1_UID, displayName: "سالم", email: "user1@example.com", emailVerified: true, photoUrl: "javascript:alert(1)", status: "pending", requestedAt: ts, updatedAt: ts,
  }));
  await assertFails(user1Db.collection("login_requests").doc(USER1_UID).set({
    userId: USER1_UID, displayName: "سالم", email: "user1@example.com", emailVerified: true, photoUrl: "http://insecure.example.com/a.jpg", status: "pending", requestedAt: ts, updatedAt: ts,
  }));
  await assertFails(user1Db.collection("login_requests").doc(USER2_UID).set({
    userId: USER2_UID, displayName: "سالم", email: "user1@example.com", emailVerified: true, status: "pending", requestedAt: ts, updatedAt: ts,
  }));
  await assertFails(user1Db.collection("login_requests").doc(USER1_UID).set({
    userId: USER1_UID, displayName: "سالم", email: "user1@example.com", emailVerified: true, status: "pending", reviewedBy: USER1_UID, requestedAt: ts, updatedAt: ts,
  }));

  // 5. Valid pending login_request creation succeeds
  await assertSucceeds(user1Db.collection("login_requests").doc(USER1_UID).set({
    userId: USER1_UID,
    displayName: "سالم الدمشقي",
    email: "user1@example.com",
    emailVerified: true,
    photoUrl: "https://lh3.googleusercontent.com/a/example",
    deviceInfo: "Pixel 9 (Android 15)",
    status: "pending",
    requestedAt: ts,
    updatedAt: ts,
  }));
  await assertSucceeds(user2Db.collection("login_requests").doc(USER2_UID).set({
    userId: USER2_UID,
    displayName: "كريم",
    email: "user2@example.com",
    emailVerified: true,
    status: "pending",
    requestedAt: ts,
    updatedAt: ts,
  }));

  // 6. While pending, user cannot self-approve, delete, list, inspect others, or enter app
  await assertFails(user1Db.collection("login_requests").doc(USER1_UID).update({ status: "approved", updatedAt: ts2 }));
  await assertFails(user1Db.collection("login_requests").doc(USER1_UID).delete());
  await assertFails(user1Db.collection("login_requests").doc(USER2_UID).get());
  await assertFails(user1Db.collection("login_requests").limit(10).get());
  await assertFails(user1Db.collection("login_requests").doc(USER1_UID).collection("history").limit(10).get());
  await assertFails(user1Db.collection("users").doc(USER1_UID).set(sampleProfile(USER1_UID)));
  await assertFails(user1Db.collection("app_announcements").doc("ann_welcome").get());

  // 7. Verified Platform Owner enters without any login_requests doc
  await assertSucceeds(ownerDb.collection("users").doc(OWNER_UID).set({ ...sampleProfile(OWNER_UID), platformOwner: true }));
  await assertSucceeds(ownerDb.collection("platform_settings").doc("global").get());

  // 8. Unverified Platform Owner email cannot bypass or read login_requests
  await assertFails(unverifiedOwnerDb.collection("login_requests").limit(10).get());
  await assertFails(unverifiedOwnerDb.collection("login_requests").doc(USER1_UID).update({ status: "approved", updatedAt: ts2 }));
  await assertFails(unverifiedOwnerDb.collection("platform_settings").doc("global").get());

  // 9. Delegated moderator CANNOT access or modify login_requests or history
  await assertFails(modDb.collection("login_requests").limit(10).get());
  await assertFails(modDb.collection("login_requests").doc(USER1_UID).get());
  await assertFails(modDb.collection("login_requests").doc(USER1_UID).update({
    status: "approved", reviewedBy: MOD_UID, reviewedAt: ts2, updatedAt: ts2,
  }));
  await assertFails(modDb.collection("login_requests").doc(USER1_UID).collection("history").doc("evt_mod").set({
    action: "approved", status: "approved", actorUid: MOD_UID, createdAt: ts2,
  }));

  // 10. Platform Owner lists (bounded), approves USER1, logs immutable history; cannot delete
  await assertSucceeds(ownerDb.collection("login_requests").limit(200).get());
  await assertFails(ownerDb.collection("login_requests").limit(201).get());
  await assertSucceeds(ownerDb.collection("login_requests").doc(USER1_UID).update({
    status: "approved",
    reviewedBy: OWNER_UID,
    reviewedByEmail: OWNER_EMAIL,
    reviewedAt: ts2,
    decisionNote: "",
    decisionCount: 1,
    updatedAt: ts2,
  }));
  await assertSucceeds(ownerDb.collection("login_requests").doc(USER1_UID).collection("history").doc("evt_1").set({
    action: "approved",
    status: "approved",
    previousStatus: "pending",
    actorUid: OWNER_UID,
    actorEmail: OWNER_EMAIL,
    createdAt: ts2,
  }));
  await assertSucceeds(ownerDb.collection("login_requests").doc(USER1_UID).collection("history").limit(50).get());
  await assertFails(ownerDb.collection("login_requests").doc(USER1_UID).collection("history").doc("evt_1").update({ note: "tamper" }));
  await assertFails(ownerDb.collection("login_requests").doc(USER1_UID).collection("history").doc("evt_1").delete());
  await assertFails(ownerDb.collection("login_requests").doc(USER1_UID).delete());

  // 11. Approved USER1 enters app but has ZERO admin privileges
  await assertSucceeds(user1Db.collection("users").doc(USER1_UID).set(sampleProfile(USER1_UID)));
  await assertSucceeds(user1Db.collection("app_announcements").doc("ann_welcome").get());
  await assertFails(user1Db.collection("admins").doc(USER1_UID).set({ role: "moderator" }));
  await assertFails(user1Db.collection("platform_settings").doc("global").update({ maintenanceMode: true }));
  await assertFails(user1Db.collection("login_requests").limit(10).get());

  // 12. Rejection flow: USER2 cannot reset, delete, or enter
  await assertSucceeds(ownerDb.collection("login_requests").doc(USER2_UID).update({
    status: "rejected",
    reviewedBy: OWNER_UID,
    reviewedAt: ts2,
    decisionNote: "الحساب غير مصرح له حالياً",
    decisionCount: 1,
    updatedAt: ts2,
  }));
  const rejSnap = await assertSucceeds(user2Db.collection("login_requests").doc(USER2_UID).get());
  if (rejSnap.data().status !== "rejected") throw new Error("Expected rejected status");
  await assertFails(user2Db.collection("login_requests").doc(USER2_UID).update({ status: "pending", updatedAt: ts2 }));
  await assertFails(user2Db.collection("login_requests").doc(USER2_UID).set({
    userId: USER2_UID, displayName: "كريم", email: "user2@example.com", emailVerified: true, status: "pending", requestedAt: ts2, updatedAt: ts2,
  }));
  await assertFails(user2Db.collection("login_requests").doc(USER2_UID).delete());
  await assertFails(user2Db.collection("users").doc(USER2_UID).set(sampleProfile(USER2_UID)));
  await assertFails(user2Db.collection("app_announcements").doc("ann_welcome").get());

  // 13. Revocation immediately blocks USER1 and MOD while preserving USER1's data; re-approval restores access
  // Revoking without revokedAt fails
  await assertFails(ownerDb.collection("login_requests").doc(USER1_UID).update({
    status: "revoked", reviewedBy: OWNER_UID, reviewedAt: ts2, decisionCount: 2, updatedAt: ts2,
  }));
  await assertSucceeds(ownerDb.collection("login_requests").doc(USER1_UID).update({
    status: "revoked",
    reviewedBy: OWNER_UID,
    reviewedAt: ts2,
    revokedAt: ts2,
    decisionNote: "إيقاف مؤقت",
    decisionCount: 2,
    updatedAt: ts2,
  }));
  await assertSucceeds(ownerDb.collection("login_requests").doc(MOD_UID).update({
    status: "revoked",
    reviewedBy: OWNER_UID,
    reviewedAt: ts2,
    revokedAt: ts2,
    decisionNote: "إلغاء مؤقت",
    decisionCount: 2,
    updatedAt: ts2,
  }));
  // Both immediately blocked from protected reads/writes
  await assertFails(user1Db.collection("users").doc(USER1_UID).get());
  await assertFails(user1Db.collection("app_announcements").doc("ann_welcome").get());
  await assertFails(modDb.collection("reports").limit(10).get());
  await assertFails(modDb.collection("app_announcements").doc("ann_welcome").update({ active: false, updatedAt: ts2 }));
  // USER1 can still inspect their own revoked status to see the gate message, and cannot delete/reset
  const revSnap = await assertSucceeds(user1Db.collection("login_requests").doc(USER1_UID).get());
  if (revSnap.data().status !== "revoked") throw new Error("Expected revoked status");
  await assertFails(user1Db.collection("login_requests").doc(USER1_UID).delete());
  // Existing user data is completely preserved
  const preservedSnap = await assertSucceeds(ownerDb.collection("users").doc(USER1_UID).get());
  if (!preservedSnap.exists || preservedSnap.data().displayName !== "مستخدم جديد") {
    throw new Error("Expected USER1 profile data to remain intact after revocation");
  }
  // Re-approve USER1 -> immediately regains access to preserved profile
  await assertSucceeds(ownerDb.collection("login_requests").doc(USER1_UID).update({
    status: "approved",
    reviewedBy: OWNER_UID,
    reviewedAt: ts2,
    decisionNote: "تمت إعادة التفعيل",
    decisionCount: 3,
    updatedAt: ts2,
  }));
  await assertSucceeds(ownerDb.collection("login_requests").doc(USER1_UID).collection("history").doc("evt_2").set({
    action: "re_approved",
    status: "approved",
    previousStatus: "revoked",
    actorUid: OWNER_UID,
    note: "تمت إعادة التفعيل",
    createdAt: ts2,
  }));
  await assertSucceeds(user1Db.collection("users").doc(USER1_UID).get());
});


