import { useState, useRef } from 'react';
import { X, Upload, MapPin, Loader2 } from 'lucide-react';
import { CATEGORIES } from '@/services/mockData';
import type { ToolCondition, ToolFormState } from '@/types';
import { classNames, conditionLabels, CURRENCY_SYMBOL } from '@/utils';

interface ToolFormProps {
  initial: ToolFormState;
  onSubmit: (form: ToolFormState) => void;
  onCancel: () => void;
  submitting: boolean;
  submitLabel: string;
}

export default function ToolForm({ initial, onSubmit, onCancel, submitting, submitLabel }: ToolFormProps) {
  const [form, setForm] = useState<ToolFormState>(initial);
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [locating, setLocating] = useState(false);
  const [locationStatus, setLocationStatus] = useState('');
  const fileRef = useRef<HTMLInputElement>(null);

  const handleDetectLocation = () => {
    if (!navigator.geolocation) {
      setLocationStatus('Geolocation is not supported by your browser. Please enter location manually.');
      return;
    }
    setLocating(true);
    setLocationStatus('');
    navigator.geolocation.getCurrentPosition(
      async (pos) => {
        const lat = Number(pos.coords.latitude.toFixed(6));
        const lon = Number(pos.coords.longitude.toFixed(6));
        setForm((f) => ({ ...f, latitude: lat, longitude: lon }));
        try {
          const resp = await fetch(
            `https://nominatim.openstreetmap.org/reverse?format=json&lat=${lat}&lon=${lon}`
          );
          if (resp.ok) {
            const data = (await resp.json()) as {
              address?: {
                city?: string;
                town?: string;
                village?: string;
                state?: string;
                postcode?: string;
              };
            };
            const addr = data.address || {};
            const city = addr.city || addr.town || addr.village || '';
            const state = addr.state || '';
            const pincode = addr.postcode || '';
            const combined = [city, state].filter(Boolean).join(', ');
            setForm((f) => ({
              ...f,
              city: city || f.city,
              state: state || f.state,
              pincode: pincode || f.pincode,
              location: combined || f.location,
            }));
          }
        } catch {
          // Coordinates still saved even if reverse geocoding fails
        }
        setLocationStatus(`Coordinates captured (${lat}, ${lon})`);
        setLocating(false);
      },
      (err) => {
        setLocating(false);
        if (err.code === err.PERMISSION_DENIED) {
          setLocationStatus('Location permission denied. You can enter city & coordinates manually.');
        } else {
          setLocationStatus('Could not detect current location. Please enter manually.');
        }
      },
      { enableHighAccuracy: true, timeout: 10000 }
    );
  };

  const update = <K extends keyof ToolFormState>(key: K, value: ToolFormState[K]) => {
    setForm((f) => ({ ...f, [key]: value }));
  };

  const addSpec = () => setForm((f) => ({ ...f, specifications: [...f.specifications, { key: '', value: '' }] }));
  const updateSpec = (i: number, field: 'key' | 'value', val: string) => {
    setForm((f) => {
      const specs = [...f.specifications];
      specs[i] = { ...specs[i], [field]: val };
      return { ...f, specifications: specs };
    });
  };
  const removeSpec = (i: number) => setForm((f) => ({ ...f, specifications: f.specifications.filter((_, idx) => idx !== i) }));

  const compressImage = (file: File): Promise<string> => {
    return new Promise((resolve) => {
      const reader = new FileReader();
      reader.onload = (e) => {
        const img = new Image();
        img.onload = () => {
          const maxDim = 800;
          let { width, height } = img;
          if (width > maxDim || height > maxDim) {
            if (width > height) {
              height = Math.round((height * maxDim) / width);
              width = maxDim;
            } else {
              width = Math.round((width * maxDim) / height);
              height = maxDim;
            }
          }
          const canvas = document.createElement('canvas');
          canvas.width = width;
          canvas.height = height;
          const ctx = canvas.getContext('2d');
          if (ctx) {
            ctx.drawImage(img, 0, 0, width, height);
            resolve(canvas.toDataURL('image/jpeg', 0.75));
          } else {
            resolve(e.target?.result as string);
          }
        };
        img.onerror = () => resolve(e.target?.result as string);
        img.src = e.target?.result as string;
      };
      reader.readAsDataURL(file);
    });
  };

  const handleImages = async (files: FileList | null) => {
    if (!files) return;
    const selectedFiles = Array.from(files).slice(0, 5);
    for (const file of selectedFiles) {
      try {
        const compressed = await compressImage(file);
        setForm((f) => ({ ...f, images: [...f.images, compressed].slice(0, 5) }));
      } catch {
        // Fallback
      }
    }
  };

  const removeImage = (i: number) => setForm((f) => ({ ...f, images: f.images.filter((_, idx) => idx !== i) }));

  const validate = (): boolean => {
    const e: Record<string, string> = {};
    if (!form.name.trim() || form.name.trim().length < 3) e.name = 'Tool name must be at least 3 characters';
    if (!form.category) e.category = 'Category is required';
    if (!form.description.trim() || form.description.trim().length < 20)
      e.description = 'Description must be at least 20 characters';
    if (!form.location.trim()) e.location = 'Location is required';
    if (!form.pricePerDay || form.pricePerDay <= 0) e.pricePerDay = 'Price must be greater than ₹0';
    if (form.pricePerDay > 100000) e.pricePerDay = 'Price cannot exceed ₹1,00,000 per day';
    if (form.securityDeposit < 0) e.securityDeposit = 'Security deposit cannot be negative';
    if (form.securityDeposit > 500000) e.securityDeposit = 'Security deposit cannot exceed ₹5,00,000';
    setErrors(e);
    return Object.keys(e).length === 0;
  };

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (validate()) onSubmit(form);
  };

  return (
    <form onSubmit={handleSubmit} className="space-y-6">
      {/* Images */}
      <div>
        <label className="label">Tool Images (up to 5)</label>
        <div className="flex flex-wrap gap-3">
          {form.images.map((img, i) => (
            <div key={i} className="relative w-24 h-24 rounded-lg overflow-hidden border border-gray-200 group">
              <img src={img} alt="" className="w-full h-full object-cover" />
              <button
                type="button"
                onClick={() => removeImage(i)}
                className="absolute top-1 right-1 w-6 h-6 rounded-full bg-black/60 text-white flex items-center justify-center opacity-0 group-hover:opacity-100 transition-opacity"
              >
                <X size={14} />
              </button>
            </div>
          ))}
          {form.images.length < 5 && (
            <button
              type="button"
              onClick={() => fileRef.current?.click()}
              className="w-24 h-24 rounded-lg border-2 border-dashed border-gray-300 flex flex-col items-center justify-center text-gray-400 hover:border-primary-400 hover:text-primary-500 transition-colors"
            >
              <Upload size={20} />
              <span className="text-xs mt-1">Upload</span>
            </button>
          )}
        </div>
        <input ref={fileRef} type="file" accept="image/*" multiple onChange={(e) => handleImages(e.target.files)} className="hidden" />
      </div>

      {/* Name + Category */}
      <div className="grid sm:grid-cols-2 gap-4">
        <div>
          <label className="label">Tool Name *</label>
          <input
            type="text"
            value={form.name}
            onChange={(e) => update('name', e.target.value)}
            placeholder="e.g. DeWalt Cordless Drill"
            className={classNames('input', errors.name && 'border-red-400')}
          />
          {errors.name && <p className="text-xs text-red-500 mt-1">{errors.name}</p>}
        </div>
        <div>
          <label className="label">Category *</label>
          <select
            value={form.category}
            onChange={(e) => update('category', e.target.value)}
            className={classNames('input', errors.category && 'border-red-400')}
          >
            <option value="">Select a category</option>
            {CATEGORIES.map((c) => <option key={c} value={c}>{c}</option>)}
          </select>
          {errors.category && <p className="text-xs text-red-500 mt-1">{errors.category}</p>}
        </div>
      </div>

      {/* Description */}
      <div>
        <div className="flex items-center justify-between">
          <label className="label">Description *</label>
          <span className={`text-xs ${form.description.length > 480 ? 'text-red-500' : 'text-gray-400'}`}>{form.description.length}/500</span>
        </div>
        <textarea
          value={form.description}
          onChange={(e) => update('description', e.target.value)}
          rows={4}
          maxLength={500}
          placeholder="Describe the tool, its condition, and what it's good for... (min 20 characters)"
          className={classNames('input resize-none', errors.description && 'border-red-400')}
        />
        {errors.description && <p className="text-xs text-red-500 mt-1">{errors.description}</p>}
      </div>

      {/* Condition + Location */}
      <div className="grid sm:grid-cols-2 gap-4">
        <div>
          <label className="label">Condition *</label>
          <select
            value={form.condition}
            onChange={(e) => update('condition', e.target.value as ToolCondition)}
            className="input"
          >
            {Object.entries(conditionLabels).map(([val, label]) => (
              <option key={val} value={val}>{label}</option>
            ))}
          </select>
        </div>
        <div>
          <label className="label">Location *</label>
          <input
            type="text"
            value={form.location}
            onChange={(e) => update('location', e.target.value)}
            placeholder="City, State"
            className={classNames('input', errors.location && 'border-red-400')}
          />
          {errors.location && <p className="text-xs text-red-500 mt-1">{errors.location}</p>}
        </div>
      </div>

      {/* Geographical Location Details (for 20 KM Nearby Discovery) */}
      <div className="rounded-xl border border-gray-200 bg-gray-50/60 p-4 space-y-3">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div>
            <p className="text-sm font-semibold text-gray-800">Tool Location & Coordinates</p>
            <p className="text-xs text-gray-500">Helps nearby renters discover your tool within 20 KM (exact address stays private).</p>
          </div>
          <button
            type="button"
            onClick={handleDetectLocation}
            disabled={locating}
            className="btn-secondary text-xs px-3 py-1.5 inline-flex items-center gap-1.5"
          >
            {locating ? <Loader2 size={14} className="animate-spin" /> : <MapPin size={14} />}
            {locating ? 'Detecting...' : 'Use Current Location'}
          </button>
        </div>
        {locationStatus && <p className="text-xs text-primary-700 font-medium">{locationStatus}</p>}
        <div className="grid sm:grid-cols-3 gap-3">
          <div>
            <label className="label">City</label>
            <input
              type="text"
              value={form.city || ''}
              onChange={(e) => update('city', e.target.value)}
              placeholder="Ahmedabad"
              className="input bg-white"
            />
          </div>
          <div>
            <label className="label">State</label>
            <input
              type="text"
              value={form.state || ''}
              onChange={(e) => update('state', e.target.value)}
              placeholder="Gujarat"
              className="input bg-white"
            />
          </div>
          <div>
            <label className="label">Pincode</label>
            <input
              type="text"
              value={form.pincode || ''}
              onChange={(e) => update('pincode', e.target.value)}
              placeholder="380009"
              className="input bg-white"
            />
          </div>
        </div>
        <div className="grid sm:grid-cols-3 gap-3">
          <div className="sm:col-span-1">
            <label className="label">Latitude</label>
            <input
              type="number"
              step="any"
              value={form.latitude ?? ''}
              onChange={(e) => update('latitude', e.target.value === '' ? undefined : Number(e.target.value))}
              placeholder="23.0225"
              className="input bg-white"
            />
          </div>
          <div className="sm:col-span-1">
            <label className="label">Longitude</label>
            <input
              type="number"
              step="any"
              value={form.longitude ?? ''}
              onChange={(e) => update('longitude', e.target.value === '' ? undefined : Number(e.target.value))}
              placeholder="72.5714"
              className="input bg-white"
            />
          </div>
          <div className="sm:col-span-1">
            <label className="label">Street Address (Private)</label>
            <input
              type="text"
              value={form.address || ''}
              onChange={(e) => update('address', e.target.value)}
              placeholder="Area / Landmark"
              className="input bg-white"
            />
          </div>
        </div>
      </div>

      {/* Price + Deposit */}
      <div className="grid sm:grid-cols-2 gap-4">
        <div>
          <label className="label">Price per Day ({CURRENCY_SYMBOL}) *</label>
          <input
            type="number"
            value={form.pricePerDay || ''}
            onChange={(e) => update('pricePerDay', Math.max(0, Number(e.target.value)))}
            placeholder="500"
            min="1"
            max="100000"
            step="1"
            onKeyDown={(e) => ['-', '+', 'e', 'E'].includes(e.key) && e.preventDefault()}
            className={classNames('input', errors.pricePerDay && 'border-red-400')}
          />
          {errors.pricePerDay && <p className="text-xs text-red-500 mt-1">{errors.pricePerDay}</p>}
        </div>
        <div>
          <label className="label">Security Deposit ({CURRENCY_SYMBOL}) *</label>
          <input
            type="number"
            value={form.securityDeposit || ''}
            onChange={(e) => update('securityDeposit', Math.max(0, Number(e.target.value)))}
            placeholder="2000"
            min="0"
            max="500000"
            step="1"
            onKeyDown={(e) => ['-', '+', 'e', 'E'].includes(e.key) && e.preventDefault()}
            className={classNames('input', errors.securityDeposit && 'border-red-400')}
          />
          {errors.securityDeposit && <p className="text-xs text-red-500 mt-1">{errors.securityDeposit}</p>}
        </div>
      </div>

      {/* Availability */}
      <div>
        <label className="flex items-center gap-2 cursor-pointer">
          <input
            type="checkbox"
            checked={form.available}
            onChange={(e) => update('available', e.target.checked)}
            className="rounded border-gray-300 text-primary-600 focus:ring-primary-500"
          />
          <span className="text-sm font-medium text-gray-700">Available for rent</span>
        </label>
      </div>

      {/* Specifications */}
      <div>
        <div className="flex items-center justify-between mb-2">
          <label className="label mb-0">Specifications</label>
          <button type="button" onClick={addSpec} className="text-sm text-primary-600 hover:text-primary-700 font-medium">+ Add spec</button>
        </div>
        <div className="space-y-2">
          {form.specifications.map((spec, i) => (
            <div key={i} className="flex gap-2">
              <input
                type="text"
                value={spec.key}
                onChange={(e) => updateSpec(i, 'key', e.target.value)}
                placeholder="Key (e.g. Voltage)"
                className="input flex-1"
              />
              <input
                type="text"
                value={spec.value}
                onChange={(e) => updateSpec(i, 'value', e.target.value)}
                placeholder="Value (e.g. 20V)"
                className="input flex-1"
              />
              <button type="button" onClick={() => removeSpec(i)} className="btn-ghost px-3">
                <X size={16} />
              </button>
            </div>
          ))}
          {form.specifications.length === 0 && (
            <p className="text-sm text-gray-400">No specifications added. Click "Add spec" to include details like voltage, weight, etc.</p>
          )}
        </div>
      </div>

      {/* Actions */}
      <div className="flex gap-3 pt-4 border-t border-gray-200">
        <button type="submit" disabled={submitting} className="btn-primary flex-1 py-3">
          {submitting ? 'Saving...' : submitLabel}
        </button>
        <button type="button" onClick={onCancel} className="btn-secondary py-3">Cancel</button>
      </div>
    </form>
  );
}
