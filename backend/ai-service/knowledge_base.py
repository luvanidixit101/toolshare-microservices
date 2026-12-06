"""Structured ToolShare platform knowledge base for grounded AI answers."""

from __future__ import annotations


PLATFORM_KNOWLEDGE = """
ToolShare Platform Guide (Peer-to-Peer Tool & Equipment Sharing Marketplace)

1. WHAT IS TOOLSHARE?
- ToolShare connects tool owners with local renters (DIYers, contractors, makers) so users can rent tools affordably instead of buying them, and owners earn money from idle tools.
- Supported categories include: Power Tools, Hand Tools, Gardening & Landscaping, Ladders & Scaffolding, Automotive, Plumbing & Electrical, Painting & Decorating, Cleaning Equipment, and Measurement & Testing.

2. FINDING TOOLS & 20 KM NEARBY SEARCH (BROWSE TOOLS PAGE)
- Opening "Browse Tools" automatically requests browser geolocation (latitude & longitude) and searches within a default 20 KM radius.
- Users can change the search radius to 5 KM, 10 KM, 20 KM, 30 KM, or 50 KM, or filter by category, price, condition, and search keywords.
- Each tool card shows the distance in KM (e.g., "2.4 km away") sorted nearest-first.
- If location permission is denied, users can enter a city/location manually or pick a location on the Browse Tools page.
- Only approved, active, and currently available tools are shown in search results.

3. LISTING A TOOL (OWNERS)
- Go to "List a Tool" (or Dashboard -> My Tools -> Add Tool).
- Required details: Tool name, category, description, condition (New / Good / Fair), daily rental price (₹/day), security deposit (₹), and location (city, state, pincode, address, latitude/longitude via GPS button or manual entry).
- Newly listed tools go through admin approval before appearing publicly in Browse Tools.
- Owners can edit tool details, pricing, availability, and location anytime from their dashboard.

4. BOOKING & RENTAL LIFECYCLE
- Renter selects start and end dates on a tool's detail page (maximum 30 days per booking).
- System checks date conflicts automatically so double-booking is prevented.
- Booking statuses: PENDING -> CONFIRMED/APPROVED -> ACTIVE (picked up) -> COMPLETED (returned), or CANCELLED / REJECTED.
- Renter & Owner can coordinate pickup/return via the in-app Chat page.

5. PAYMENTS & SECURITY DEPOSIT
- Payments are processed in INR (₹) via Razorpay (UPI, cards, netbanking) or test/mock mode in development.
- Total payable = (Price per day × Rental days) + Refundable Security Deposit + Platform/Service fee (if applicable).
- Security deposit is held against damage/late return and released/refunded after the tool is returned in good condition.

6. ACCOUNT, AUTHENTICATION & MOBILE NUMBER REQUIREMENT
- Users can sign up or log in with Email + Password or "Continue with Google".
- After login/registration, a valid 10-digit Indian mobile number (+91) is required on the "Complete Your Profile" screen before booking or listing tools, so owners and renters can coordinate pickups safely.
- Users can update their profile details and location from the Profile page.

7. SUPPORT & TROUBLESHOOTING
- If location detection is blocked: allow location access in browser site settings or use the manual location option on Browse Tools.
- If a payment or booking fails: check internet connection, verify mobile number is saved in Profile, and check "My Bookings" for current status.
""".strip()


FAQ_TOPICS: list[tuple[tuple[str, ...], str]] = [
    (
        ("nearby", "20 km", "radius", "location", "distance", "gps", "around me", "near me"),
        "On the **Browse Tools** page, ToolShare automatically uses your browser location to show approved, available tools within a **20 KM radius**, sorted nearest-first with exact distance on each card. You can switch the radius between **5, 10, 20, 30, or 50 KM**, or enter a city manually if location permission is off.",
    ),
    (
        ("list", "add tool", "rent out", "owner", "sell", "earn", "publish"),
        "To list a tool, go to **Add Tool / List a Tool**, enter the title, category, condition, daily price (₹), refundable security deposit (₹), and set your location (using GPS or manual city/pincode/address). Once submitted, an admin reviews and approves the listing before it appears in Browse Tools.",
    ),
    (
        ("book", "booking", "reserve", "rent", "days", "cancel", "pickup"),
        "To book a tool, open its detail page, choose your start and end dates (up to **30 days**), and submit a booking request. Once approved/confirmed and paid, coordinate pickup with the owner via **Chat**. You can track all requests under **My Bookings**.",
    ),
    (
        ("pay", "payment", "razorpay", "deposit", "refund", "fee", "upi", "price"),
        "ToolShare supports **INR (₹)** payments via **Razorpay** (cards, UPI, netbanking). Each rental includes the daily rate multiplied by rental days plus a **refundable security deposit**, which is returned once the tool is handed back in good condition.",
    ),
    (
        ("mobile", "phone", "profile", "verify", "google", "login", "register", "signup"),
        "You can sign in using **Email & Password** or **Continue with Google**. Every account must add a **10-digit Indian mobile number (+91)** on the Complete Profile screen so renters and owners can coordinate pickups reliably.",
    ),
]


def match_website_faq(query: str) -> str | None:
    """Return a targeted website FAQ answer when the query matches platform topics."""
    q = query.lower()
    matched: list[str] = []
    for keywords, answer in FAQ_TOPICS:
        if any(kw in q for kw in keywords):
            matched.append(answer)
    if not matched:
        return None
    return "\n\n".join(matched[:2])
