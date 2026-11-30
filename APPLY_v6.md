# Apply v6 (on top of v5.2): roles, 2FA, security lab, rate limiting

1. Copy the folders in this zip over your project (same relative paths). Nothing is deleted. `HealthController.java` is not in this zip because it is already in your project.
2. **Create your `backend/.env` additions** (see `backend/.env.example`; never commit `.env`):
   `TWOFA_ENCRYPTION_KEY` (32+ random characters), `ADMIN_EMAIL`, `ADMIN_INITIAL_PASSWORD`. Leave `LAB_MODE=off` until you demo.
3. Backend: `mvn test` (the pure-logic tests passed 88/88 here with a stand-in test runner; Maven's own total will also include the Spring tests). If the build complains about a missing Spring class, run Maven > Reload project in IntelliJ.
4. Start the backend. Look for `Administrator account ... was created`, then **delete `ADMIN_INITIAL_PASSWORD` from `.env`**.
5. Frontend: `npm run build`, then `npm run dev`. Hard refresh (Ctrl+F5).
6. Database: Hibernate adds nullable columns to `users` and a new `security_events` table automatically. Existing accounts stay customers.
7. Test the two roles: sign in as the administrator (set up 2FA, save the recovery codes), then as a normal customer, then type `/admin` as the customer (you should see "Administrators only").
8. Docs: `docs/ADMIN_AND_2FA.md`, `docs/SECURITY_LAB.md`, `docs/SECURITY.md`, `docs/API.md`.
