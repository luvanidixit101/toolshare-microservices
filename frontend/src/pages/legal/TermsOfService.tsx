import { Link } from 'react-router-dom';
import { FileText, ArrowLeft } from 'lucide-react';

export default function TermsOfService() {
  return (
    <div className="max-w-3xl mx-auto px-4 sm:px-6 lg:px-8 py-12">
      <Link to="/" className="inline-flex items-center gap-1.5 text-sm text-primary-600 hover:text-primary-700 font-medium mb-6">
        <ArrowLeft size={16} /> Back to Home
      </Link>

      <div className="flex items-center gap-3 mb-6">
        <div className="w-10 h-10 rounded-lg bg-primary-100 text-primary-600 flex items-center justify-center">
          <FileText size={22} />
        </div>
        <div>
          <h1 className="text-2xl font-bold text-gray-900">Terms of Service</h1>
          <p className="text-sm text-gray-500">Last updated: November 2026</p>
        </div>
      </div>

      <div className="prose prose-sm max-w-none text-gray-700 space-y-6">
        <section>
          <h2 className="text-lg font-semibold text-gray-900">1. Acceptance of Terms</h2>
          <p>
            By accessing or using ToolShare ("Platform"), you agree to be bound by these Terms of Service.
            If you do not agree to these terms, please do not use the Platform.
          </p>
        </section>

        <section>
          <h2 className="text-lg font-semibold text-gray-900">2. Description of Service</h2>
          <p>
            ToolShare is a peer-to-peer marketplace that enables users to list, discover, and rent tools
            from other users in their community. We facilitate the connection between tool owners and renters
            but are not a party to the rental transaction itself.
          </p>
        </section>

        <section>
          <h2 className="text-lg font-semibold text-gray-900">3. User Accounts</h2>
          <p>
            You must register for an account to list or rent tools. You are responsible for maintaining the
            confidentiality of your account credentials and for all activities under your account. You must
            provide accurate and complete information during registration.
          </p>
        </section>

        <section>
          <h2 className="text-lg font-semibold text-gray-900">4. Tool Listings & Rentals</h2>
          <ul className="list-disc pl-5 space-y-1">
            <li>Owners must accurately describe their tools, including condition, pricing, and availability.</li>
            <li>Renters agree to use tools responsibly and return them in the same condition.</li>
            <li>Security deposits are held to cover potential damage and are refundable upon safe return.</li>
            <li>Rental periods, pricing, and delivery terms are agreed between the owner and renter.</li>
          </ul>
        </section>

        <section>
          <h2 className="text-lg font-semibold text-gray-900">5. Payments</h2>
          <p>
            All payments are processed securely through Razorpay. ToolShare may charge a service fee on
            each transaction. Refund policies are subject to our refund guidelines and applicable laws.
          </p>
        </section>

        <section>
          <h2 className="text-lg font-semibold text-gray-900">6. Prohibited Activities</h2>
          <ul className="list-disc pl-5 space-y-1">
            <li>Listing stolen, illegal, or hazardous items.</li>
            <li>Providing false information or misrepresenting tool condition.</li>
            <li>Attempting to bypass the payment system for off-platform transactions.</li>
            <li>Harassment, abuse, or discrimination against other users.</li>
          </ul>
        </section>

        <section>
          <h2 className="text-lg font-semibold text-gray-900">7. Limitation of Liability</h2>
          <p>
            ToolShare acts as a marketplace facilitator and is not liable for damages, injuries, or losses
            arising from tool rentals. Users engage in transactions at their own risk.
          </p>
        </section>

        <section>
          <h2 className="text-lg font-semibold text-gray-900">8. Contact Us</h2>
          <p>
            If you have any questions about these Terms, please contact us at{' '}
            <a href="mailto:support@toolshare.com" className="text-primary-600 hover:underline">
              support@toolshare.com
            </a>.
          </p>
        </section>
      </div>
    </div>
  );
}
