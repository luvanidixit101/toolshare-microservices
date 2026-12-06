import { useState, useEffect } from 'react';
import { useNavigate, useLocation, Navigate } from 'react-router-dom';
import { Phone, AlertCircle, CheckCircle2, Loader2 } from 'lucide-react';
import AuthLayout from '@/components/layout/AuthLayout';
import { useAuth } from '@/context/AuthContext';
import { completeProfile, checkMobileAvailability } from '@/services/profileService';
import { toast } from '@/components/common/Toast';

export default function CompleteProfile() {
  const { isAuthenticated, profileCompleted, profileChecking, markProfileCompleted } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const from = (location.state as { from?: string })?.from || '/';

  const [countryCode, setCountryCode] = useState('+91');
  const [digits, setDigits] = useState('');
  const [error, setError] = useState('');
  const [availabilityNote, setAvailabilityNote] = useState('');
  const [loading, setLoading] = useState(false);

  useEffect(() => {
    if (!/^[6-9]\d{9}$/.test(digits)) {
      setAvailabilityNote('');
      return;
    }
    const timer = setTimeout(async () => {
      try {
        const res = await checkMobileAvailability(`${countryCode}${digits}`);
        if (!res.available) {
          setError(res.message || 'This mobile number is already in use');
          setAvailabilityNote('');
        } else {
          setError('');
          setAvailabilityNote('Mobile number is available');
        }
      } catch {
        // Ignore background availability check failure; submit still validates on backend
      }
    }, 350);
    return () => clearTimeout(timer);
  }, [digits, countryCode]);

  if (!isAuthenticated) {
    return <Navigate to="/auth/login" replace />;
  }

  if (!profileChecking && profileCompleted) {
    return <Navigate to={from !== '/complete-profile' ? from : '/'} replace />;
  }

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError('');

    const cleaned = digits.replace(/\D/g, '');
    if (!/^[6-9]\d{9}$/.test(cleaned)) {
      setError('Enter a valid 10-digit Indian mobile number starting with 6–9.');
      return;
    }

    const fullMobile = `${countryCode}${cleaned}`;
    setLoading(true);
    try {
      const res = await completeProfile(fullMobile);
      if (res.profileCompleted) {
        markProfileCompleted();
        toast('success', res.message || 'Profile completed successfully!');
        navigate(from !== '/complete-profile' ? from : '/', { replace: true });
      }
    } catch (err: unknown) {
      const msg = (err as { message?: string })?.message || 'Failed to save mobile number. Please try again.';
      setError(msg);
      toast('error', msg);
    } finally {
      setLoading(false);
    }
  };

  return (
    <AuthLayout
      title="Complete Your Profile"
      subtitle="Please add your mobile number to continue using ToolShare."
    >
      {error && (
        <div className="mb-4 flex items-center gap-2 rounded-lg bg-red-50 border border-red-200 px-4 py-3 text-sm text-red-700">
          <AlertCircle size={16} className="shrink-0" />
          <span>{error}</span>
        </div>
      )}

      <form onSubmit={handleSubmit} className="space-y-4">
        <div>
          <label className="label">Mobile Number *</label>
          <div className="flex gap-2">
            <select
              value={countryCode}
              onChange={(e) => setCountryCode(e.target.value)}
              className="input w-24 text-center font-medium bg-gray-50"
              aria-label="Country code"
            >
              <option value="+91">IN +91</option>
            </select>
            <div className="relative flex-1">
              <Phone size={16} className="absolute left-3.5 top-1/2 -translate-y-1/2 text-gray-400" />
              <input
                type="tel"
                inputMode="numeric"
                maxLength={10}
                value={digits}
                onChange={(e) => {
                  const val = e.target.value.replace(/\D/g, '').slice(0, 10);
                  setDigits(val);
                  if (error) setError('');
                }}
                placeholder="9876543210"
                className="input pl-10"
                required
              />
            </div>
          </div>
          <p className="text-xs text-gray-500 mt-1.5">
            Enter your 10-digit Indian mobile number (required for bookings & owner contact).
          </p>
          {availabilityNote && !error && (
            <p className="text-xs text-green-600 mt-1 flex items-center gap-1">
              <CheckCircle2 size={13} /> {availabilityNote}
            </p>
          )}
        </div>

        <button
          type="submit"
          disabled={loading}
          className="btn-primary w-full py-2.5 flex items-center justify-center gap-2"
        >
          {loading ? (
            <>
              <Loader2 size={16} className="animate-spin" />
              <span>Saving...</span>
            </>
          ) : (
            <span>Save & Continue</span>
          )}
        </button>
      </form>
    </AuthLayout>
  );
}
