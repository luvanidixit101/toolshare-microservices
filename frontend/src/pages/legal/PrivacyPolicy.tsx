import { Link } from 'react-router-dom';
import { Shield, ArrowLeft } from 'lucide-react';

export default function PrivacyPolicy() {
  return (
    <div className="max-w-3xl mx-auto px-4 sm:px-6 lg:px-8 py-12">
      <Link to="/" className="inline-flex items-center gap-1.5 text-sm text-primary-600 hover:text-primary-700 font-medium mb-6">
        <ArrowLeft size={16} /> Back to Home
      </Link>

      <div className="flex items-center gap-3 mb-6">
        <div className="w-10 h-10 rounded-lg bg-green-100 text-green-600 flex items-center justify-center">
          <Shield size={22} />
        </div>
        <div>
          <h1 className="text-2xl font-bold text-gray-900">Privacy Policy</h1>
          <p className="text-sm text-gray-500">Last updated: November 2026</p>
        </div>
      </div>

      <div className="prose prose-sm max-w-none text-gray-700 space-y-6">
        <section>
          <h2 className="text-lg font-semibold text-gray-900">1. Information We Collect</h2>
          <p>We collect the following types of information:</p>
          <ul className="list-disc pl-5 space-y-1">
            <li><strong>Account Information:</strong> Name, email address, phone number, and password when you register.</li>
            <li><strong>Profile Information:</strong> Profile photo, bio, and location you choose to provide.</li>
            <li><strong>Transaction Data:</strong> Booking details, payment information (processed by Razorpay), and rental history.</li>
            <li><strong>Usage Data:</strong> Pages visited, search queries, and interactions with the platform.</li>
          </ul>
        </section>

        <section>
          <h2 className="text-lg font-semibold text-gray-900">2. How We Use Your Information</h2>
          <ul className="list-disc pl-5 space-y-1">
            <li>To provide, maintain, and improve our services.</li>
            <li>To process transactions and send related notifications.</li>
            <li>To communicate with you about your account, bookings, and platform updates.</li>
            <li>To ensure platform safety and prevent fraud.</li>
            <li>To personalize your experience and provide recommendations.</li>
          </ul>
        </section>

        <section>
          <h2 className="text-lg font-semibold text-gray-900">3. Information Sharing</h2>
          <p>
            We do not sell your personal information. We may share limited information with:
          </p>
          <ul className="list-disc pl-5 space-y-1">
            <li><strong>Other Users:</strong> Your public profile, tool listings, and reviews are visible to other users.</li>
            <li><strong>Payment Processors:</strong> Razorpay processes payment data under their own privacy policy.</li>
            <li><strong>Service Providers:</strong> Third-party services that help us operate the platform (e.g., email, analytics).</li>
            <li><strong>Legal Requirements:</strong> When required by law or to protect our rights.</li>
          </ul>
        </section>

        <section>
          <h2 className="text-lg font-semibold text-gray-900">4. Data Security</h2>
          <p>
            We implement industry-standard security measures including encryption, secure authentication (JWT),
            and regular security audits to protect your data. However, no method of transmission over the
            internet is 100% secure.
          </p>
        </section>

        <section>
          <h2 className="text-lg font-semibold text-gray-900">5. Cookies</h2>
          <p>
            We use cookies and local storage to maintain your session, remember preferences, and analyze
            platform usage. You can manage cookie preferences through your browser settings.
          </p>
        </section>

        <section>
          <h2 className="text-lg font-semibold text-gray-900">6. Your Rights</h2>
          <ul className="list-disc pl-5 space-y-1">
            <li>Access and download your personal data.</li>
            <li>Correct inaccurate information in your profile.</li>
            <li>Delete your account and associated data.</li>
            <li>Opt out of promotional communications.</li>
          </ul>
        </section>

        <section>
          <h2 className="text-lg font-semibold text-gray-900">7. Contact Us</h2>
          <p>
            For privacy-related questions or requests, contact our Data Protection team at{' '}
            <a href="mailto:privacy@toolshare.com" className="text-primary-600 hover:underline">
              privacy@toolshare.com
            </a>.
          </p>
        </section>
      </div>
    </div>
  );
}
