import React, { useState, useEffect } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  Shield, MapPin, Lock, CheckCircle2, ArrowRight, Truck, UserCheck, CreditCard,
  Smartphone, Building, Wallet, ExternalLink
} from 'lucide-react';
import Modal from '@/components/common/Modal';
import { createBooking, cancelBooking } from '@/services/bookingService';
import { createPayment, confirmPayment } from '@/services/paymentService';
import type { Tool } from '@/types';
import { formatPrice, getToolImage } from '@/utils';
import { toast } from '@/components/common/Toast';
import { useAuth } from '@/context/AuthContext';

interface CheckoutModalProps {
  open: boolean;
  onClose: () => void;
  tool: Tool;
  initialStartDate?: string;
  initialEndDate?: string;
}

// Dynamically ensure Razorpay SDK script is loaded
const loadRazorpayScript = (): Promise<boolean> => {
  return new Promise((resolve) => {
    if ((window as unknown as { Razorpay?: unknown }).Razorpay) {
      resolve(true);
      return;
    }
    const script = document.createElement('script');
    script.src = 'https://checkout.razorpay.com/v1/checkout.js';
    script.async = true;
    script.onload = () => resolve(true);
    script.onerror = () => resolve(false);
    document.body.appendChild(script);
  });
};

export default function CheckoutModal({
  open,
  onClose,
  tool,
  initialStartDate = '',
  initialEndDate = '',
}: CheckoutModalProps) {
  const navigate = useNavigate();
  const { user } = useAuth();

  const isOwner = !!user && !!tool && user.id === tool.ownerId;

  // Step state: 1 = Dates & Delivery, 2 = Razorpay Checkout Confirmation, 3 = Processing
  const [step, setStep] = useState<1 | 2 | 3>(1);

  // Form states
  const [startDate, setStartDate] = useState(initialStartDate);
  const [endDate, setEndDate] = useState(initialEndDate);
  const [fulfillment, setFulfillment] = useState<'PICKUP' | 'DELIVERY'>('PICKUP');
  const [contactPhone, setContactPhone] = useState('');
  const [deliveryAddress, setDeliveryAddress] = useState('');

  const [processing, setProcessing] = useState(false);
  const [processingMessage, setProcessingMessage] = useState('');

  // Razorpay Key from environment
  const razorpayKeyId = import.meta.env.VITE_RAZORPAY_KEY_ID || '';

  // Warn in dev if key is missing
  if (import.meta.env.DEV && !razorpayKeyId) {
    console.warn('[ToolShare] VITE_RAZORPAY_KEY_ID is not set. Razorpay payments will fail.');
  }

  useEffect(() => {
    if (open) {
      if (initialStartDate) setStartDate(initialStartDate);
      if (initialEndDate) setEndDate(initialEndDate);
      setStep(1);
      setProcessing(false);
    }
  }, [open, initialStartDate, initialEndDate]);

  const daysBetween = (s: string, e: string) => {
    if (!s || !e) return 1;
    const d = new Date(e).getTime() - new Date(s).getTime();
    return Math.max(1, Math.ceil(d / 86400000));
  };

  const rentalDays = daysBetween(startDate, endDate);
  const rentalTotal = tool.pricePerDay * rentalDays;
  const deliveryFee = fulfillment === 'DELIVERY' ? 250 : 0;
  const grandTotal = rentalTotal + tool.securityDeposit + deliveryFee;

  const handleNextToPayment = () => {
    if (isOwner) {
      toast('error', 'You cannot book your own tool.');
      return;
    }
    if (!startDate || !endDate) {
      toast('error', 'Please select both pick-up and return dates.');
      return;
    }
    if (new Date(endDate) <= new Date(startDate)) {
      toast('error', 'Return date must be after pick-up date.');
      return;
    }
    if (fulfillment === 'DELIVERY' && !deliveryAddress.trim()) {
      toast('error', 'Please provide a delivery address.');
      return;
    }
    if (contactPhone && !/^[6-9]\d{9}$/.test(contactPhone)) {
      toast('error', 'Please enter a valid 10-digit Indian mobile number.');
      return;
    }
    setStep(2);
  };

  const handlePayWithRazorpay = async () => {
    if (isOwner) {
      toast('error', 'You cannot book your own tool.');
      return;
    }

    setStep(3);
    setProcessing(true);
    setProcessingMessage('Connecting to Razorpay Secure Gateway...');

    const scriptLoaded = await loadRazorpayScript();
    if (!scriptLoaded) {
      setProcessing(false);
      setStep(2);
      toast('error', 'Could not load Razorpay SDK. Please check your internet connection.');
      return;
    }

    try {
      // Step A: Create Booking reservation
      setProcessingMessage('Creating rental reservation...');
      const booking = await createBooking({
        toolId: tool.id,
        startDate,
        endDate,
        fulfillmentMethod: fulfillment,
        deliveryAddress: fulfillment === 'DELIVERY' ? deliveryAddress.trim() : undefined,
        contactPhone: contactPhone ? `+91${contactPhone}` : undefined,
      });

      // Step B: Create Payment record in DB
      setProcessingMessage('Initializing Razorpay transaction...');
      let payment;
      try {
        payment = await createPayment({
          bookingId: booking.id,
          ownerId: tool.ownerId,
          amount: grandTotal,
          currency: 'INR',
        });
      } catch (payErr) {
        await cancelBooking(booking.id).catch(() => {});
        throw payErr;
      }

      // Step C: Trigger Razorpay Standard Checkout Popup
      const options = {
        key: razorpayKeyId,
        amount: Math.round(grandTotal * 100), // Amount in paise
        currency: 'INR',
        order_id: payment.razorpayOrderId,
        name: 'ToolShare Rentals',
        description: `Rental: ${tool.name} (${rentalDays} day${rentalDays > 1 ? 's' : ''})`,
        image: getToolImage(tool.images, tool.category),
        handler: async (response: { razorpay_payment_id: string; razorpay_order_id?: string; razorpay_signature?: string }) => {
          setProcessingMessage('Verifying Razorpay payment authorization...');
          try {
            const confirmed = await confirmPayment(payment.id, {
              transactionRef: response.razorpay_payment_id,
              razorpayPaymentId: response.razorpay_payment_id,
              razorpayOrderId: response.razorpay_order_id,
              razorpaySignature: response.razorpay_signature,
            });
            toast('success', `Payment Successful! Transaction ID: ${response.razorpay_payment_id}`);
            onClose();

            const params = new URLSearchParams({
              paymentId: confirmed.id,
              bookingId: booking.id,
              txnId: response.razorpay_payment_id,
            });
            navigate(`/payments/success?${params.toString()}`);
          } catch (err: unknown) {
            const e = err as { message?: string };
            setProcessing(false);
            setStep(2);
            toast(
              'error',
              e?.message ||
                `Payment captured (${response.razorpay_payment_id}) but server verification failed. Please contact support with your Transaction ID.`
            );
          }
        },
        prefill: {
          name: user ? `${user.firstName} ${user.lastName}`.trim() : '',
          email: user?.email || '',
          contact: contactPhone ? `+91${contactPhone}` : '',
        },
        notes: {
          bookingId: booking.id,
          toolId: tool.id,
          toolName: tool.name,
          fulfillment: fulfillment,
        },
        theme: {
          color: '#1d4ed8', // Razorpay / ToolShare brand blue
        },
        modal: {
          ondismiss: () => {
            cancelBooking(booking.id).catch(() => {});
            setProcessing(false);
            setStep(2);
            toast('info', 'Razorpay payment checkout closed.');
          },
        },
      };

      const RazorpayConstructor = (window as unknown as { Razorpay: new (opts: typeof options) => { open: () => void; on: (event: string, cb: (res: { error?: { description?: string } }) => void) => void } }).Razorpay;
      const rzpInstance = new RazorpayConstructor(options);
      rzpInstance.on('payment.failed', (resp) => {
        cancelBooking(booking.id).catch(() => {});
        setProcessing(false);
        setStep(2);
        toast('error', resp.error?.description || 'Payment failed or was cancelled by user.');
      });

      rzpInstance.open();
    } catch (err: unknown) {
      const e = err as { message?: string };
      setProcessing(false);
      setStep(2);
      toast('error', e?.message || 'Failed to complete rental booking.');
    }
  };

  return (
    <Modal
      open={open}
      onClose={() => !processing && onClose()}
      title={step === 3 ? 'Processing Payment' : 'Complete Tool Rental'}
      size="xl"
    >
      <div className="space-y-6">
        {/* Progress indicator */}
        <div className="flex items-center justify-between px-2 sm:px-6 py-3 bg-gray-50 border-y border-gray-100 rounded-xl">
          <div className="flex items-center gap-2">
            <span className={`w-7 h-7 rounded-full text-xs font-bold flex items-center justify-center transition-colors ${step >= 1 ? 'bg-primary-600 text-white' : 'bg-gray-200 text-gray-600'}`}>
              1
            </span>
            <span className={`text-sm font-medium ${step >= 1 ? 'text-gray-900' : 'text-gray-400'}`}>Rental Details</span>
          </div>
          <div className="h-0.5 w-8 sm:w-16 bg-gray-200" />
          <div className="flex items-center gap-2">
            <span className={`w-7 h-7 rounded-full text-xs font-bold flex items-center justify-center transition-colors ${step >= 2 ? 'bg-blue-600 text-white' : 'bg-gray-200 text-gray-600'}`}>
              2
            </span>
            <span className={`text-sm font-medium ${step >= 2 ? 'text-blue-900 font-semibold' : 'text-gray-400'}`}>Razorpay Checkout</span>
          </div>
          <div className="h-0.5 w-8 sm:w-16 bg-gray-200" />
          <div className="flex items-center gap-2">
            <span className={`w-7 h-7 rounded-full text-xs font-bold flex items-center justify-center transition-colors ${step === 3 ? 'bg-green-600 text-white' : 'bg-gray-200 text-gray-600'}`}>
              3
            </span>
            <span className={`text-sm font-medium ${step === 3 ? 'text-green-700 font-semibold' : 'text-gray-400'}`}>Confirmation</span>
          </div>
        </div>

        {/* Step 1: Dates & Delivery/Pickup */}
        {step === 1 && (
          <div className="grid lg:grid-cols-5 gap-6">
            <div className="lg:col-span-3 space-y-5">
              {/* Tool Summary banner */}
              <div className="flex gap-4 p-3.5 bg-primary-50/50 rounded-xl border border-primary-100/80 items-center">
                <img
                  src={getToolImage(tool.images, tool.category)}
                  alt={tool.name}
                  className="w-16 h-16 rounded-lg object-cover shrink-0"
                  onError={(e) => { e.currentTarget.src = getToolImage([], tool.category); }}
                />
                <div>
                  <h4 className="font-semibold text-gray-900">{tool.name}</h4>
                  <p className="text-xs text-gray-500 mt-0.5 flex items-center gap-1">
                    <MapPin size={12} /> {tool.location} • {formatPrice(tool.pricePerDay)}/day
                  </p>
                </div>
              </div>

              {/* Dates Selection */}
              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label className="label text-xs">Pick-up Date</label>
                  <input
                    type="date"
                    value={startDate}
                    min={new Date().toISOString().slice(0, 10)}
                    onChange={(e) => setStartDate(e.target.value)}
                    className="input text-sm"
                  />
                </div>
                <div>
                  <label className="label text-xs">Return Date</label>
                  <input
                    type="date"
                    value={endDate}
                    min={startDate || new Date().toISOString().slice(0, 10)}
                    onChange={(e) => setEndDate(e.target.value)}
                    className="input text-sm"
                  />
                </div>
              </div>

              {/* Fulfillment option */}
              <div>
                <label className="label text-xs">Fulfillment Method</label>
                <div className="grid grid-cols-2 gap-3">
                  <button
                    type="button"
                    onClick={() => setFulfillment('PICKUP')}
                    className={`p-3.5 border rounded-xl flex flex-col items-start gap-1 transition-all ${fulfillment === 'PICKUP' ? 'border-primary-600 bg-primary-50/30 ring-2 ring-primary-500/20' : 'border-gray-200 hover:border-gray-300'}`}
                  >
                    <div className="flex items-center justify-between w-full">
                      <span className="font-semibold text-sm text-gray-900 flex items-center gap-1.5">
                        <UserCheck size={16} className="text-primary-600" /> Self Pick-up
                      </span>
                      <span className="text-xs text-green-600 font-semibold bg-green-50 px-2 py-0.5 rounded-full">FREE</span>
                    </div>
                    <span className="text-xs text-gray-500 text-left">Pick up directly from owner location in {tool.location}</span>
                  </button>

                  <button
                    type="button"
                    onClick={() => setFulfillment('DELIVERY')}
                    className={`p-3.5 border rounded-xl flex flex-col items-start gap-1 transition-all ${fulfillment === 'DELIVERY' ? 'border-primary-600 bg-primary-50/30 ring-2 ring-primary-500/20' : 'border-gray-200 hover:border-gray-300'}`}
                  >
                    <div className="flex items-center justify-between w-full">
                      <span className="font-semibold text-sm text-gray-900 flex items-center gap-1.5">
                        <Truck size={16} className="text-primary-600" /> Doorstep Delivery
                      </span>
                      <span className="text-xs text-gray-700 font-semibold">₹250</span>
                    </div>
                    <span className="text-xs text-gray-500 text-left">Direct delivery & pick-up service at your address</span>
                  </button>
                </div>
              </div>

              {/* Contact info & address if delivery */}
              <div className="space-y-3">
                <div>
                  <label className="label text-xs">Mobile Contact Number (for Delivery & SMS)</label>
                  <div className="relative flex rounded-lg border border-gray-300 shadow-sm focus-within:border-primary-500 focus-within:ring-1 focus-within:ring-primary-500 overflow-hidden">
                    <div className="flex items-center gap-1 px-3 bg-gray-50 border-r border-gray-300 text-gray-700 text-sm font-semibold select-none">
                      <span>🇮🇳</span>
                      <span>+91</span>
                    </div>
                    <input
                      type="tel"
                      placeholder="98765 43210"
                      value={contactPhone}
                      onChange={(e) => {
                        let digits = e.target.value.replace(/\D/g, '');
                        if (digits.startsWith('91') && digits.length > 10) digits = digits.slice(2);
                        setContactPhone(digits.slice(0, 10));
                      }}
                      maxLength={10}
                      className="w-full px-3 py-2.5 text-sm bg-white text-gray-900 placeholder:text-gray-400 focus:outline-none"
                    />
                  </div>
                  {contactPhone.length > 0 && contactPhone.length < 10 && (
                    <p className="text-[11px] text-amber-600 mt-1">Enter a valid 10-digit mobile number</p>
                  )}
                  {contactPhone.length === 10 && !/^[6-9]\d{9}$/.test(contactPhone) && (
                    <p className="text-[11px] text-red-600 mt-1">Number must start with 6, 7, 8, or 9</p>
                  )}
                </div>
                {fulfillment === 'DELIVERY' && (
                  <div>
                    <label className="label text-xs">Delivery Address</label>
                    <textarea
                      rows={2}
                      placeholder="Enter house no., street address, city, pincode"
                      value={deliveryAddress}
                      onChange={(e) => setDeliveryAddress(e.target.value)}
                      className="input text-sm"
                    />
                  </div>
                )}
              </div>
            </div>

            {/* Price breakdown sidebar */}
            <div className="lg:col-span-2">
              <div className="bg-gray-50 border border-gray-200 rounded-xl p-4 space-y-4">
                <h4 className="font-semibold text-gray-900 text-sm border-b border-gray-200 pb-2.5">Rental Breakdown</h4>

                <div className="space-y-2 text-xs text-gray-600">
                  <div className="flex justify-between">
                    <span>Rate / day</span>
                    <span className="font-medium text-gray-900">{formatPrice(tool.pricePerDay)}</span>
                  </div>
                  <div className="flex justify-between">
                    <span>Duration</span>
                    <span className="font-medium text-gray-900">{rentalDays} day{rentalDays > 1 ? 's' : ''}</span>
                  </div>
                  <div className="flex justify-between pt-1 border-t border-gray-200/60">
                    <span>Tool Rental Subtotal</span>
                    <span className="font-medium text-gray-900">{formatPrice(rentalTotal)}</span>
                  </div>
                  <div className="flex justify-between">
                    <span>Refundable Deposit</span>
                    <span className="font-medium text-gray-900">{formatPrice(tool.securityDeposit)}</span>
                  </div>
                  {fulfillment === 'DELIVERY' && (
                    <div className="flex justify-between text-primary-700">
                      <span>Delivery & Return Fee</span>
                      <span className="font-medium">₹250</span>
                    </div>
                  )}
                </div>

                <div className="pt-3 border-t border-gray-200 flex items-baseline justify-between">
                  <div>
                    <span className="text-xs font-semibold text-gray-500 uppercase">Grand Total</span>
                    <p className="text-xs text-gray-400">Includes deposit & taxes</p>
                  </div>
                  <span className="text-xl font-extrabold text-blue-600">{formatPrice(grandTotal)}</span>
                </div>

                <button
                  type="button"
                  onClick={handleNextToPayment}
                  className="btn-primary w-full py-3 flex items-center justify-center gap-2 text-sm bg-blue-600 hover:bg-blue-700"
                >
                  Proceed to Payment <ArrowRight size={16} />
                </button>
              </div>
            </div>
          </div>
        )}

        {/* Step 2: 100% Razorpay Exclusive Gateway */}
        {step === 2 && (
          <div className="grid lg:grid-cols-5 gap-6">
            <div className="lg:col-span-3 space-y-4">
              {/* Razorpay Banner & Trust Card */}
              <div className="bg-gradient-to-br from-slate-900 via-blue-950 to-slate-900 text-white rounded-2xl p-6 shadow-xl border border-blue-500/30 space-y-5">
                <div className="flex items-center justify-between pb-4 border-b border-white/10">
                  <div className="flex items-center gap-3">
                    <div className="w-10 h-10 rounded-xl bg-blue-600 text-white flex items-center justify-center font-black text-xl shadow-md ring-2 ring-blue-400/30">
                      R
                    </div>
                    <div>
                      <div className="flex items-center gap-2">
                        <h4 className="font-bold text-base text-white tracking-tight">Razorpay Secure Checkout</h4>
                        <span className="text-[10px] font-bold bg-blue-500/30 text-blue-300 border border-blue-400/30 px-2 py-0.5 rounded-full uppercase">
                          Official Gateway
                        </span>
                      </div>
                      <p className="text-xs text-blue-200/80">India&apos;s Leading Trusted Payments Platform</p>
                    </div>
                  </div>
                </div>

                {/* All Payment Options Handled Securely Inside Razorpay */}
                <div>
                  <p className="text-xs font-semibold text-slate-300 uppercase tracking-wider mb-2.5">
                    Pay seamlessly via Razorpay standard modal using:
                  </p>
                  <div className="grid grid-cols-2 gap-2.5">
                    <div className="p-3 bg-white/5 border border-white/10 rounded-xl flex items-center gap-3">
                      <Smartphone size={20} className="text-blue-400 shrink-0" />
                      <div>
                        <span className="text-xs font-semibold text-white block">UPI & QR Code</span>
                        <span className="text-[10px] text-slate-400">Google Pay, PhonePe, Paytm, BHIM</span>
                      </div>
                    </div>

                    <div className="p-3 bg-white/5 border border-white/10 rounded-xl flex items-center gap-3">
                      <CreditCard size={20} className="text-blue-400 shrink-0" />
                      <div>
                        <span className="text-xs font-semibold text-white block">Debit & Credit Cards</span>
                        <span className="text-[10px] text-slate-400">Visa, Mastercard, RuPay, Maestro</span>
                      </div>
                    </div>

                    <div className="p-3 bg-white/5 border border-white/10 rounded-xl flex items-center gap-3">
                      <Building size={20} className="text-blue-400 shrink-0" />
                      <div>
                        <span className="text-xs font-semibold text-white block">Net Banking</span>
                        <span className="text-[10px] text-slate-400">HDFC, SBI, ICICI, Axis & 50+ banks</span>
                      </div>
                    </div>

                    <div className="p-3 bg-white/5 border border-white/10 rounded-xl flex items-center gap-3">
                      <Wallet size={20} className="text-blue-400 shrink-0" />
                      <div>
                        <span className="text-xs font-semibold text-white block">Wallets & PayLater</span>
                        <span className="text-[10px] text-slate-400">Paytm, MobiKwik & more</span>
                      </div>
                    </div>
                  </div>
                </div>

                {/* Active Key Status */}
                <div className="p-3 bg-blue-900/30 rounded-xl border border-blue-400/20 text-xs flex items-center justify-between text-blue-200">
                  <div className="flex items-center gap-2">
                    <span className="w-2 h-2 rounded-full bg-green-400 animate-pulse" />
                    <span className="font-medium font-mono text-[11px]">
                      Razorpay Key: {razorpayKeyId.slice(0, 14)}...
                    </span>
                  </div>
                  <span className="text-[11px] text-blue-300 font-semibold flex items-center gap-1">
                    Ready for Checkout <ExternalLink size={12} />
                  </span>
                </div>

                {/* Trust guarantee */}
                <div className="pt-2 border-t border-white/10 flex items-center justify-between text-[11px] text-slate-400">
                  <span className="flex items-center gap-1.5 text-blue-300">
                    <Shield size={14} className="text-blue-400" />
                    256-Bit SSL Encrypted
                  </span>
                  <span>PCI-DSS Level 1 Compliant</span>
                  <span>Instant Refund Guarantee</span>
                </div>
              </div>
            </div>

            {/* Order confirmation summary & Pay Button */}
            <div className="lg:col-span-2">
              <div className="bg-gray-50 border border-gray-200 rounded-xl p-4 space-y-4">
                <h4 className="font-semibold text-gray-900 text-sm border-b border-gray-200 pb-2.5">Final Confirmation</h4>

                <div className="space-y-2 text-xs text-gray-600">
                  <div className="flex justify-between">
                    <span>Tool</span>
                    <span className="font-medium text-gray-900 truncate max-w-[140px]">{tool.name}</span>
                  </div>
                  <div className="flex justify-between">
                    <span>Rental Period</span>
                    <span className="font-medium text-gray-900">{rentalDays} Days</span>
                  </div>
                  <div className="flex justify-between">
                    <span>Fulfillment</span>
                    <span className="font-medium text-gray-900">{fulfillment === 'PICKUP' ? 'Self Pickup' : 'Delivery'}</span>
                  </div>
                  <div className="flex justify-between">
                    <span>Payment Gateway</span>
                    <span className="font-semibold text-blue-600 flex items-center gap-1">
                      <span className="w-3.5 h-3.5 rounded bg-blue-600 text-white text-[9px] font-black inline-flex items-center justify-center">R</span>
                      Razorpay
                    </span>
                  </div>
                  <div className="flex justify-between pt-1 border-t border-gray-200/60">
                    <span>Total Amount</span>
                    <span className="font-bold text-gray-900">{formatPrice(grandTotal)}</span>
                  </div>
                </div>

                <div className="pt-3 border-t border-gray-200 space-y-2.5">
                  <button
                    type="button"
                    onClick={handlePayWithRazorpay}
                    className="w-full py-3.5 px-4 rounded-xl flex items-center justify-center gap-2 text-sm font-bold text-white shadow-lg bg-blue-600 hover:bg-blue-700 active:bg-blue-800 transition-all hover:shadow-blue-500/25"
                  >
                    <Lock size={16} /> Pay {formatPrice(grandTotal)} with Razorpay
                  </button>

                  <button
                    type="button"
                    onClick={() => setStep(1)}
                    className="w-full py-2 text-xs text-gray-500 hover:text-gray-700 font-medium transition-colors"
                  >
                    ← Back to Rental Details
                  </button>
                </div>

                <div className="flex items-center justify-center gap-1.5 text-[11px] text-gray-500 pt-1">
                  <CheckCircle2 size={13} className="text-green-600" />
                  <span>Official Razorpay Partner Integration</span>
                </div>
              </div>
            </div>
          </div>
        )}

        {/* Step 3: Processing Overlay */}
        {step === 3 && (
          <div className="py-12 px-4 text-center space-y-6">
            <div className="relative inline-flex items-center justify-center">
              <div className="w-20 h-20 rounded-full border-4 border-blue-200 border-t-blue-600 animate-spin" />
              <div className="absolute inset-0 flex items-center justify-center text-blue-600">
                <Lock size={28} />
              </div>
            </div>

            <div className="space-y-2">
              <h3 className="text-xl font-bold text-gray-900">Processing Your Rental & Payment</h3>
              <p className="text-sm text-gray-600 animate-pulse">{processingMessage}</p>
            </div>

            <div className="max-w-xs mx-auto p-3 bg-gray-50 rounded-xl border border-gray-200 text-xs text-gray-500 flex items-center gap-2 justify-center">
              <Shield size={14} className="text-green-600" />
              <span>Verifying with Razorpay & ToolShare</span>
            </div>
          </div>
        )}
      </div>
    </Modal>
  );
}
