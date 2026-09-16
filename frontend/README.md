# ToolShare Frontend Client ⚛️

> **React 18 + TypeScript + Vite Peer-to-Peer Rental Single Page Application**

This directory contains the user-facing web application for ToolShare, built with React 18, TypeScript, Tailwind CSS, and Vite.

---

## 🛠️ Technology Stack

- **Framework**: React 18
- **Language**: TypeScript 5.5 (Strict Mode enabled)
- **Build Tool**: Vite 5.4
- **Styling**: Tailwind CSS 3.4
- **Icons**: Lucide React
- **HTTP Client**: Axios
- **Routing**: React Router DOM v6
- **Auth & State**: React Context API (`AuthContext`)

---

## 📁 Directory Structure

```
src/
├── components/                    # Reusable UI components
│   ├── common/                    # Generic UI components (Button, Input, Modal, Badge, etc.)
│   ├── layout/                    # Page layout (Navbar, Footer, Sidebar, Layout)
│   └── tools/                     # Tool domain components (ToolCard, SearchBar, CategoryFilter)
├── pages/                         # Route level view pages
│   ├── admin/                     # Platform governance & management dashboards
│   ├── auth/                      # Login, Register & Password reset pages
│   ├── bookings/                  # User reservation & rental management views
│   ├── chat/                      # Direct messaging UI
│   ├── home/                      # Dashboard & landing page
│   ├── payments/                  # Checkout, transaction & payout screens
│   ├── profile/                   # User profile & rating management
│   └── tools/                     # Tool exploration, detailed view & creation forms
├── services/                      # Modular API communication services
│   ├── adminService.ts            # Admin API integrations
│   ├── api.ts                     # Axios client instance with auth interceptors
│   ├── authService.ts             # Auth & token endpoints
│   ├── bookingService.ts          # Booking lifecycle endpoints
│   ├── paymentService.ts          # Payment gateway endpoints
│   └── toolService.ts             # Tool catalog & search endpoints
├── context/                       # Global React Context providers
│   └── AuthContext.tsx            # Global user session & auth state
├── hooks/                         # Custom React hooks
├── types/                         # Shared TypeScript interfaces & types
└── utils/                         # Date formatters, validation & helper functions
```

---

## ⚡ Setup & Development

### 1. Install Dependencies
```bash
npm install
```

### 2. Configure Environment
Copy `.env.example` to `.env`:
```bash
cp .env.example .env
```

Ensure `VITE_API_BASE_URL` points to the API Gateway:
```properties
VITE_API_BASE_URL=http://localhost:8080/api
```

### 3. Start Development Server
```bash
npm run dev
```
The application will be accessible at: **`http://localhost:5173`**

---

## 🧪 Development Scripts

| Command | Purpose |
| :--- | :--- |
| `npm run dev` | Starts Vite local development server with HMR |
| `npm run build` | Compiles production bundle into `dist/` folder |
| `npm run preview` | Previews production build locally |
| `npm run lint` | Runs ESLint analysis for code quality |
| `npm run typecheck` | Validates TypeScript types across the codebase |
