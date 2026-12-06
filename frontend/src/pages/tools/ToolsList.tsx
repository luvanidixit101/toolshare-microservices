import { useState, useEffect, useRef, useCallback } from 'react';
import { useSearchParams } from 'react-router-dom';
import { Search, SlidersHorizontal, X, MapPin, Navigation, Loader2, AlertCircle } from 'lucide-react';
import { getTools, getNearbyTools } from '@/services/toolService';
import type { Tool, ToolFilters, NearbyToolFilters, PaginatedResult } from '@/types';
import ToolCard from '@/components/tools/ToolCard';
import FilterPanel from '@/components/tools/FilterPanel';
import Pagination from '@/components/common/Pagination';
import { ToolCardSkeleton } from '@/components/common/LoadingSpinner';
import { EmptyState, ErrorState } from '@/components/common/EmptyState';

const RADIUS_OPTIONS = [5, 10, 20, 30, 50];

const CITY_PRESETS = [
  { label: 'Ahmedabad', lat: 23.0225, lon: 72.5714 },
  { label: 'Gandhinagar', lat: 23.2156, lon: 72.6369 },
  { label: 'Surat', lat: 21.1702, lon: 72.8311 },
  { label: 'Vadodara', lat: 22.3072, lon: 73.1812 },
  { label: 'Rajkot', lat: 22.3039, lon: 70.8022 },
  { label: 'Mumbai', lat: 19.076, lon: 72.8777 },
  { label: 'Delhi', lat: 28.6139, lon: 77.209 },
  { label: 'Bengaluru', lat: 12.9716, lon: 77.5946 },
];

export default function ToolsList() {
  const [searchParams, setSearchParams] = useSearchParams();
  const [filters, setFilters] = useState<ToolFilters>({
    search: searchParams.get('search') || '',
    category: searchParams.get('category') || '',
    location: searchParams.get('location') || '',
    sort: 'newest',
    page: 1,
    size: 9,
  });

  // Geolocation & nearby radius state (default 20 KM)
  const [coords, setCoords] = useState<{ lat: number; lon: number; label: string } | null>(null);
  const [radius, setRadius] = useState<number>(20);
  const [nearbySort, setNearbySort] = useState<NearbyToolFilters['sort']>('nearest');
  const [locating, setLocating] = useState<boolean>(true);
  const [locationError, setLocationError] = useState<string>('');
  const [showLocationPicker, setShowLocationPicker] = useState<boolean>(false);
  const [manualLat, setManualLat] = useState<string>('');
  const [manualLon, setManualLon] = useState<string>('');
  const geoRequestedRef = useRef(false);

  const [searchText, setSearchText] = useState(filters.search || '');
  const [data, setData] = useState<PaginatedResult<Tool> | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [showFilters, setShowFilters] = useState(false);
  const debounceRef = useRef<ReturnType<typeof setTimeout> | null>(null);

  const detectCurrentLocation = useCallback(() => {
    if (!navigator.geolocation) {
      setLocating(false);
      setLocationError('Geolocation is not supported by your browser. Please select a location manually.');
      setShowLocationPicker(true);
      return;
    }
    setLocating(true);
    setLocationError('');
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        const lat = Number(pos.coords.latitude.toFixed(5));
        const lon = Number(pos.coords.longitude.toFixed(5));
        setCoords({ lat, lon, label: 'Near your current location' });
        setManualLat(String(lat));
        setManualLon(String(lon));
        setLocating(false);
        setShowLocationPicker(false);
      },
      (err) => {
        setLocating(false);
        setShowLocationPicker(true);
        if (err.code === err.PERMISSION_DENIED) {
          setLocationError('Location access is blocked. Enable location permission or select a location manually.');
        } else if (err.code === err.TIMEOUT) {
          setLocationError('Location request timed out. Retry or select a location manually.');
        } else {
          setLocationError("We couldn't detect your current location. Select a location manually or browse all tools.");
        }
      },
      { enableHighAccuracy: true, timeout: 10000 }
    );
  }, []);

  // Automatically request location once when Browse Tools opens
  useEffect(() => {
    if (geoRequestedRef.current) return;
    geoRequestedRef.current = true;
    detectCurrentLocation();
  }, [detectCurrentLocation]);

  // Debounce search input
  useEffect(() => {
    if (debounceRef.current) clearTimeout(debounceRef.current);
    debounceRef.current = setTimeout(() => {
      setFilters((prev) => {
        if (prev.search === searchText) return prev;
        return { ...prev, search: searchText, page: 1 };
      });
    }, 400);
    return () => { if (debounceRef.current) clearTimeout(debounceRef.current); };
  }, [searchText]);

  // Fetch tools (nearby Haversine query when coords active, otherwise standard Browse Tools)
  useEffect(() => {
    if (locating) return;
    let active = true;
    setLoading(true);
    setError(null);

    const request = coords
      ? getNearbyTools({
          latitude: coords.lat,
          longitude: coords.lon,
          radius,
          search: filters.search,
          category: filters.category,
          minPrice: filters.minPrice,
          maxPrice: filters.maxPrice,
          minRating: filters.minRating,
          availableOnly: filters.availableOnly ?? true,
          sort: nearbySort,
          page: filters.page,
          size: filters.size,
        })
      : getTools(filters);

    request
      .then((res) => { if (active) setData(res); })
      .catch((err) => { if (active) setError(err?.message || 'Failed to load tools'); })
      .finally(() => { if (active) setLoading(false); });

    return () => { active = false; };
  }, [coords, radius, nearbySort, filters, locating]);

  const update = (patch: Partial<ToolFilters>) => {
    if (patch.search !== undefined && patch.search !== searchText) {
      setSearchText(patch.search);
    }
    const next = { ...filters, ...patch };
    setFilters(next);
    const params = new URLSearchParams();
    if (next.search) params.set('search', next.search);
    if (next.category) params.set('category', next.category);
    if (next.location) params.set('location', next.location);
    setSearchParams(params);
  };

  const handleManualCoordsSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    const lat = Number(manualLat);
    const lon = Number(manualLon);
    if (Number.isNaN(lat) || lat < -90 || lat > 90 || Number.isNaN(lon) || lon < -180 || lon > 180) {
      setLocationError('The selected location is invalid. Enter valid latitude (-90 to 90) and longitude (-180 to 180).');
      return;
    }
    setLocationError('');
    setCoords({ lat, lon, label: `Custom location (${lat.toFixed(3)}, ${lon.toFixed(3)})` });
    setShowLocationPicker(false);
    update({ page: 1 });
  };

  const sortOptions = coords
    ? ([
        { value: 'nearest', label: 'Nearest First' },
        { value: 'price_asc', label: 'Price: Low to High' },
        { value: 'price_desc', label: 'Price: High to Low' },
        { value: 'rating_desc', label: 'Top Rated' },
        { value: 'newest', label: 'Newest' },
      ] as const)
    : ([
        { value: 'newest', label: 'Newest' },
        { value: 'price_asc', label: 'Price: Low to High' },
        { value: 'price_desc', label: 'Price: High to Low' },
        { value: 'rating_desc', label: 'Top Rated' },
      ] as const);

  return (
    <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-8">
      <div className="mb-5">
        <h1 className="text-3xl font-bold text-gray-900">Browse Tools</h1>
        <p className="text-gray-500 mt-1">Find the perfect tool for your next project</p>
      </div>

      {/* Location & Radius Bar */}
      <div className="card p-3.5 mb-5 flex flex-col md:flex-row md:items-center md:justify-between gap-3 bg-primary-50/40 border-primary-100">
        <div className="flex items-center gap-2 text-sm">
          {locating ? (
            <>
              <Loader2 size={16} className="animate-spin text-primary-600 shrink-0" />
              <span className="text-gray-700 font-medium">Detecting your current location...</span>
            </>
          ) : coords ? (
            <>
              <MapPin size={16} className="text-primary-600 shrink-0" />
              <span className="text-gray-800 font-medium">{coords.label}</span>
            </>
          ) : (
            <>
              <MapPin size={16} className="text-gray-400 shrink-0" />
              <span className="text-gray-600">Showing all tools (location filter off)</span>
            </>
          )}
        </div>

        <div className="flex flex-wrap items-center gap-2.5">
          {coords && (
            <div className="flex items-center gap-1.5">
              <label htmlFor="radius-select" className="text-xs font-medium text-gray-600">
                Search radius:
              </label>
              <select
                id="radius-select"
                value={radius}
                onChange={(e) => {
                  setRadius(Number(e.target.value));
                  update({ page: 1 });
                }}
                className="text-xs font-semibold rounded-lg border border-gray-300 bg-white px-2.5 py-1.5 focus:outline-none focus:ring-2 focus:ring-primary-500/20"
              >
                {RADIUS_OPTIONS.map((r) => (
                  <option key={r} value={r}>{r} KM</option>
                ))}
              </select>
            </div>
          )}

          <button
            type="button"
            onClick={() => setShowLocationPicker((v) => !v)}
            className="text-xs font-semibold text-primary-700 hover:text-primary-800 bg-white border border-primary-200 rounded-lg px-3 py-1.5"
          >
            {coords ? 'Change Location' : 'Select Location'}
          </button>

          <button
            type="button"
            onClick={detectCurrentLocation}
            disabled={locating}
            className="text-xs font-semibold text-gray-700 hover:text-gray-900 bg-white border border-gray-200 rounded-lg px-2.5 py-1.5 inline-flex items-center gap-1"
            title="Detect current GPS location"
          >
            <Navigation size={12} /> Retry GPS
          </button>
        </div>
      </div>

      {/* Location Error / Permission Denied */}
      {locationError && (
        <div className="mb-5 flex flex-wrap items-center justify-between gap-2 rounded-lg bg-amber-50 border border-amber-200 px-4 py-3 text-sm text-amber-800">
          <div className="flex items-center gap-2">
            <AlertCircle size={16} className="shrink-0" />
            <span>{locationError}</span>
          </div>
          {coords && (
            <button
              type="button"
              onClick={() => { setCoords(null); setLocationError(''); setShowLocationPicker(false); }}
              className="text-xs font-semibold underline"
            >
              Browse All Tools
            </button>
          )}
        </div>
      )}

      {/* Manual Location Picker */}
      {showLocationPicker && (
        <div className="card p-4 mb-5 space-y-3 bg-gray-50/70">
          <div className="flex items-center justify-between">
            <p className="text-xs font-semibold text-gray-600 uppercase tracking-wider">
              Select a city or enter coordinates
            </p>
            {coords && (
              <button
                type="button"
                onClick={() => { setCoords(null); setShowLocationPicker(false); update({ page: 1 }); }}
                className="text-xs text-gray-500 hover:text-gray-800 underline"
              >
                Show all locations
              </button>
            )}
          </div>
          <div className="flex flex-wrap gap-2">
            {CITY_PRESETS.map((city) => (
              <button
                key={city.label}
                type="button"
                onClick={() => {
                  setCoords({ lat: city.lat, lon: city.lon, label: `Near ${city.label}` });
                  setManualLat(String(city.lat));
                  setManualLon(String(city.lon));
                  setLocationError('');
                  setShowLocationPicker(false);
                  update({ page: 1 });
                }}
                className="px-3 py-1.5 rounded-lg text-xs font-medium bg-white border border-gray-200 hover:border-primary-400 hover:text-primary-700"
              >
                {city.label}
              </button>
            ))}
          </div>
          <form onSubmit={handleManualCoordsSubmit} className="flex flex-wrap items-end gap-2 pt-1">
            <div>
              <label className="label text-xs">Latitude</label>
              <input
                type="number"
                step="any"
                value={manualLat}
                onChange={(e) => setManualLat(e.target.value)}
                placeholder="23.0225"
                className="input bg-white w-32 text-xs py-1.5"
              />
            </div>
            <div>
              <label className="label text-xs">Longitude</label>
              <input
                type="number"
                step="any"
                value={manualLon}
                onChange={(e) => setManualLon(e.target.value)}
                placeholder="72.5714"
                className="input bg-white w-32 text-xs py-1.5"
              />
            </div>
            <button type="submit" className="btn-primary text-xs px-3.5 py-2">
              Apply
            </button>
          </form>
        </div>
      )}

      {/* Search bar */}
      <div className="flex gap-3 mb-6">
        <div className="relative flex-1">
          <Search className="absolute left-3 top-1/2 -translate-y-1/2 text-gray-400" size={20} />
          <input
            type="text"
            value={searchText}
            onChange={(e) => setSearchText(e.target.value)}
            placeholder="Search tools by name or keyword..."
            className="input pl-10"
          />
        </div>
        <button
          onClick={() => setShowFilters(!showFilters)}
          className="btn-secondary lg:hidden"
        >
          <SlidersHorizontal size={18} /> Filters
        </button>
      </div>

      <div className="flex gap-6">
        {/* Desktop filters */}
        <aside className="hidden lg:block w-64 shrink-0">
          <div className="sticky top-20">
            <FilterPanel filters={filters} onChange={update} />
          </div>
        </aside>

        {/* Mobile filter drawer */}
        {showFilters && (
          <div className="lg:hidden fixed inset-0 z-50 flex">
            <div className="absolute inset-0 bg-black/50" onClick={() => setShowFilters(false)} />
            <div className="relative w-80 max-w-[85vw] bg-white p-5 overflow-y-auto animate-slide-in ml-auto">
              <div className="flex justify-end mb-2">
                <button onClick={() => setShowFilters(false)} className="text-gray-400"><X size={20} /></button>
              </div>
              <FilterPanel filters={filters} onChange={(f) => { update(f); setShowFilters(false); }} />
            </div>
          </div>
        )}

        {/* Results */}
        <div className="flex-1 min-w-0">
          {/* Sort bar */}
          <div className="flex items-center justify-between mb-4">
            <p className="text-sm text-gray-500">
              {loading || locating
                ? 'Loading...'
                : `${data?.total ?? 0} tool${(data?.total ?? 0) !== 1 ? 's' : ''} found${coords ? ` within ${radius} KM` : ''}`}
            </p>
            <div className="flex items-center gap-2">
              <span className="text-sm text-gray-500 hidden sm:block">Sort by</span>
              <select
                value={coords ? nearbySort : filters.sort}
                onChange={(e) => {
                  if (coords) {
                    setNearbySort(e.target.value as NearbyToolFilters['sort']);
                    update({ page: 1 });
                  } else {
                    update({ sort: e.target.value as ToolFilters['sort'], page: 1 });
                  }
                }}
                className="text-sm rounded-lg border border-gray-300 px-3 py-2 focus:outline-none focus:ring-2 focus:ring-primary-500/20 focus:border-primary-500"
              >
                {sortOptions.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}
              </select>
            </div>
          </div>

          {error && <ErrorState message={error} onRetry={() => setFilters({ ...filters })} />}

          {!error && (loading || locating) && (
            <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-3 gap-5">
              {Array.from({ length: 6 }).map((_, i) => <ToolCardSkeleton key={i} />)}
            </div>
          )}

          {!error && !loading && !locating && data && data.items.length === 0 && (
            <EmptyState
              title={coords ? `No tools found within ${radius} KM of your location` : 'No tools found'}
              message={
                coords
                  ? `No tools found within ${radius} KM of your location. Try increasing the search radius.`
                  : "Try adjusting your filters or search terms to find what you're looking for."
              }
              action={
                <div className="flex flex-wrap justify-center gap-2">
                  {coords && radius < 50 && (
                    <button onClick={() => { setRadius(50); update({ page: 1 }); }} className="btn-primary">
                      Expand to 50 KM
                    </button>
                  )}
                  <button
                    onClick={() => update({ search: '', category: '', location: '', minPrice: undefined, maxPrice: undefined, minRating: undefined, availableOnly: undefined, page: 1 })}
                    className="btn-secondary"
                  >
                    Clear Filters
                  </button>
                </div>
              }
            />
          )}

          {!error && !loading && !locating && data && data.items.length > 0 && (
            <>
              <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-3 gap-5">
                {data.items.map((tool) => <ToolCard key={tool.id} tool={tool} />)}
              </div>
              <Pagination page={data.page} totalPages={data.totalPages} onChange={(p) => update({ page: p })} />
            </>
          )}
        </div>
      </div>
    </div>
  );
}
