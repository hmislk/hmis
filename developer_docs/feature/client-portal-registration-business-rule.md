# Client Portal Registration: Business Rules

Applies to patient registration through the online portal and the kiosk. The mobile app, online payment, receipts and authorized-person registration are separate features.

## Rules
1. A patient starts by entering a phone number (the kiosk also accepts an email address). An OTP sent to that contact must be confirmed before anything else is shown.
2. After the OTP, the patients already saved under that phone number are listed. The patient picks one and creates a user account to manage it. Several patients can share one phone; each is selectable.
3. If no patient exists under that phone number, or the patient is not in the list, the patient enters their details and a new patient is created.
4. Duplicate rule for a new patient: same phone number, same name and same date of birth. On a match the system links the existing patient and creates no new one.
5. Every new patient gets a PHN at once, also while the registration awaits approval. The system generates it; nobody types it.
6. One user account manages one patient. A person cannot hold two accounts.
7. Each hospital sets whether new registrations need staff approval, through an Application Option. It is off by default. The online portal and the kiosk follow the same setting. Accounts made by staff need no approval.
8. When approval is required, the account is Pending. The patient can log in and sees the status and PHN only. Booking, complaints and records stay hidden until staff approve.
9. When approval is not required, the account is approved at once and the records linked to the patient under that phone number are available.
10. Only staff with the approval privilege can decide. Approving a registration also activates the portal account. Rejecting needs a reason, and the patient sees it.
11. Each decision records who decided, when, and the outcome (Approved or Rejected). An account approved without staff records the time and the note that approval was not required.
12. A lost phone is handled by the hospital as an emergency theft outside this feature. The portal has no self-service recovery for it.

## Configuration and privileges
- Application Option (Administration, Manage Institutions, Preferences, Application Options): `Client Portal - Require Staff Approval of New Registrations`. Existing Client Portal keys keep their meaning.
- Application Option `Client Portal - Registration Form Extra Fields`: optional fields (`nic`, `address`, `email`) on the new-patient form. The default form is Title, Name, Gender and Date of Birth.
- Privilege `ClientPortalApproveRegistrations` ("Approve Client Portal Registrations"). The queue is under OPD, Approve Online Registrations.

## For developers
- `ClientAccount` holds the account, channel and approval fields (`approvalStatus`, `approvedBy`, `approvedAt`, `approvalComments`). A null status means an account made before approvals; it counts as approved. Migration v2.40.0 adds the columns.
- PHN comes from `applicationController.createNewPersonalHealthNumberQuietly`; the online channel sets the registration source to `ONLINE_SELF`.
- Pure rules (duplicate match, first approval state) are in `ClientPortalRegistrationRules`.
- Every portal page that returns booking or record data must check `clientPortalSessionController.approved`, not only `loggedIn`. Today the home page and complaints do.
- See [Changing existing options](../configuration/application-options.md#changing-existing-options) and the security-privileges skill.
