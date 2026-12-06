import { useState, useEffect, useRef, useCallback } from 'react';
import { Link } from 'react-router-dom';
import {
  MapPin,
  Navigation,
  Search,
  Map as MapIcon,
  List as ListIcon,
  Loader2,
  AlertCircle,
  SlidersHorizontal,
} from 'lucide-react';
import { getNearbyTools } from '@/services/toolService';
import { CATEGORIES } from '@/services/mockData';
import type { Tool } from '@/types';
import { CURRENCY_SYMBOL, classNames } from '@/utils';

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

interface LeafletMapLike {
  remove: () => void;
  setView: (coords: [number, number], zoom: number) => void;
}

declare global {
  interface Window {
    L?: {
      map: (el: HTMLElement) => LeafletMapLike;
      tileLayer: (url: string, opts: Record<string, unknown>) => { addTo: (m: LeafletMapLike) => void };
      circle: (coords: [number, number], opts: Record<string, unknown>) => { addTo: (m: LeafletMapLike) => void };
      circleMarker: (coords: [number, number], opts: Record<string, unknown>) => {
        addTo: (m: LeafletMapLike) => { bindPopup: (html: string) => void };
      };
      marker: (coords: [number, number]) => {
        addTo: (m: LeafletMapLike) => { bindPopup: (html: string) => void };
      };
    };
  }
}

export default function NearbyTools() {
  const [coords, setCoords] = useState<{ lat: number; lon: number; label: string } | null>(null);
  const [manualLat, setManualLat] = useState('');
  const [manualLon, setManualLon] = useState('');
  const [showManual, setShowManual] = useState(false);

  const [radius, setRadius] = useState<number>(20);
  const [search, setSearch] = useState('');
  const [category, setCategory] = useState('');
  const [minPrice, setMinPrice] = useState('');
  const [maxPrice, setMaxPrice] = useState('');
  const [availableOnly, setAvailableOnly] = useState(true);
  const [sort, setSort] = useState<'nearest' | 'price_asc' | 'price_desc'>('nearest');
  const [viewMode, setViewMode] = useState<'list' | 'map'>('list');

  const [tools, setTools] = useState<Tool[]>([]);
  const [total, setTotal] = useState(0);
  const [page, setPage] = useState(1);
  const [totalPages, setTotalPages] = useState(1);
  const [loading, setLoading] = useState(false);
  const [locating, setLocating] = useState(false);
  const [error, setError] = useState('');

  const mapContainerRef = useRef<HTMLDivElement>(null);
  const mapInstanceRef = useRef<LeafletMapLike | null>(null);

  const requestLocation = useCallback(() => {
    if (!navigator.geolocation) {
      setError('Geolocation is not supported by your browser. Please select a city manually.');
      setShowManual(true);
      return;
    }
    setLocating(true);
    setError('');
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        const lat = Number(pos.coords.latitude.toFixed(5));
        const lon = Number(pos.coords.longitude.toFixed(5));
        setCoords({ lat, lon, label: `Current Location (${lat}, ${lon})` });
        setManualLat(String(lat));
        setManualLon(String(lon));
        setPage(1);
        setLocating(false);
      },
      (err) => {
        setLocating(false);
        setShowManual(true);
        if (err.code === err.PERMISSION_DENIED) {
          setError('Location permission denied. Select a city or enter coordinates manually below.');
        } else if (err.code === err.TIMEOUT) {
          setError('Location request timed out. Please try again or select a city manually.');
        } else {
          setError('Unable to retrieve your location. Please select a city manually.');
        }
      },
      { enableHighAccuracy: true, timeout: 10000 }
    );
  }, []);

  // Fetch nearby tools whenever coords or filters change
  useEffect(() => {
    if (!coords) return;
    let cancelled = false;
    setLoading(true);
    setError('');
    getNearbyTools({
      latitude: coords.lat,
      longitude: coords.lon,
      radius,
      search: search.trim() || undefined,
      category: category || undefined,
      minPrice: minPrice ? Number(minPrice) : undefined,
      maxPrice: maxPrice ? Number(maxPrice) : undefined,
      availableOnly,
      sort,
      page,
      size: 12,
    })
      .then((res) => {
        if (!cancelled) {
          setTools(res.items);
          setTotal(res.total);
          setTotalPages(res.totalPages || 1);
        }
      })
      .catch((err: unknown) => {
        if (!cancelled) {
          const msg = (err as { message?: string })?.message || 'Failed to load nearby tools.';
          setError(msg);
        }
      })
      .finally(() => {
        if (!cancelled) setLoading(false);
      });
    return () => {
      cancelled = true;
    };
  }, [coords, radius, search, category, minPrice, maxPrice, availableOnly, sort, page]);

  // Render Leaflet OpenStreetMap when in map mode
  useEffect(() => {
    if (viewMode !== 'map' || !coords) return;

    const ensureLeafletAndRender = async () => {
      if (!document.getElementById('leaflet-css')) {
        const link = document.createElement('link');
        link.id = 'leaflet-css';
        link.rel = 'stylesheet';
        link.href = 'https://unpkg.com/leaflet@1.9.4/dist/leaflet.css';
        document.head.appendChild(link);
      }
      if (!window.L) {
        await new Promise<void>((resolve, reject) => {
          const existing = document.getElementById('leaflet-js');
          if (existing) {
            existing.addEventListener('load', () => resolve());
            return;
          }
          const script = document.createElement('script');
          script.id = 'leaflet-js';
          script.src = 'https://unpkg.com/leaflet@1.9.4/dist/leaflet.js';
          script.onload = () => resolve();
          script.onerror = () => reject(new Error('Failed to load Leaflet map library'));
          document.body.appendChild(script);
        });
      }

      if (!mapContainerRef.current || !window.L) return;
      if (mapInstanceRef.current) {
        mapInstanceRef.current.remove();
        mapInstanceRef.current = null;
      }

      const map = window.L.map(mapContainerRef.current);
      map.setView([coords.lat, coords.lon], radius <= 10 ? 12 : radius <= 25 ? 11 : 10);
      window.L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
        attribution: '&copy; OpenStreetMap contributors',
      }).addTo(map);

      // Approximate user center + radius ring
      window.L.circle([coords.lat, coords.lon], {
        radius: radius * 1000,
        color: '#2563eb',
        fillColor: '#3b82f6',
        fillOpacity: 0.08,
        weight: 2,
      }).addTo(map);

      window.L.circleMarker([coords.lat, coords.lon], {
        radius: 8,
        color: '#1d4ed8',
        fillColor: '#2563eb',
        fillOpacity: 1,
      })
        .addTo(map)
        .bindPopup('<strong>Your Selected Location</strong>');

      tools.forEach((t) => {
        if (typeof t.latitude === 'number' && typeof t.longitude === 'number' && window.L) {
          const distLabel = t.distanceKm !== undefined ? `${t.distanceKm.toFixed(1)} KM away` : '';
          window.L.marker([t.latitude, t.longitude])
            .addTo(map)
            .bindPopup(
              `<div style="min-width:160px">
                <strong>${t.name}</strong><br/>
                <span>${t.category} &bull; ${CURRENCY_SYMBOL}${t.pricePerDay}/day</span><br/>
                <span style="color:#2563eb;font-weight:600">${distLabel}</span><br/>
                <a href="/tools/${t.id}" style="color:#1d4ed8;text-decoration:underline">View Details</a>
              </div>`
            );
        }
      });

      mapInstanceRef.current = map;
    };

    void ensureLeafletAndRender();

    return () => {
      if (mapInstanceRef.current) {
        mapInstanceRef.current.remove();
        mapInstanceRef.current = null;
      }
    };
  }, [viewMode, coords, tools, radius]);

  const handleManualApply = (e: React.FormEvent) => {
    e.preventDefault();
    const lat = Number(manualLat);
    const lon = Number(manualLon);
    if (Number.isNaN(lat) || lat < -90 || lat > 90 || Number.isNaN(lon) || lon < -180 || lon > 180) {
      setError('Enter valid latitude (-90 to 90) and longitude (-180 to 180).');
      return;
    }
    setError('');
    setCoords({ lat, lon, label: `Custom (${lat.toFixed(4)}, ${lon.toFixed(4)})` });
    setPage(1);
  };

  return (
    <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 py-8 space-y-6">
      {/* Header */}
      <div className="flex flex-col md:flex-row md:items-center md:justify-between gap-4">
        <div>
          <h1 className="text-3xl font-bold text-gray-900">Tools Near You</h1>
          <p className="text-gray-500 mt-1">Discover tools available around your location.</p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <button
            type="button"
            onClick={requestLocation}
            disabled={locating}
            className="btn-primary px-4 py-2 text-sm inline-flex items-center gap-2"
          >
            {locating ? <Loader2 size={16} className="animate-spin" /> : <Navigation size={16} />}
            {locating ? 'Locating...' : 'Use Current Location'}
          </button>
          <button
            type="button"
            onClick={() => setShowManual((v) => !v)}
            className="btn-secondary px-3 py-2 text-sm inline-flex items-center gap-1.5"
          >
            <MapPin size={15} />
            Select City / Coordinates
          </button>
        </div>
      </div>

      {/* Selected Location Banner + Radius */}
      <div className="card p-4 flex flex-col lg:flex-row lg:items-center lg:justify-between gap-4">
        <div className="flex items-center gap-2.5 text-sm">
          <MapPin size={18} className="text-primary-600 shrink-0" />
          {coords ? (
            <span className="text-gray-800">
              Showing tools within <strong>{radius} KM</strong> of <strong>{coords.label}</strong>
              {!loading && <span className="text-gray-500 ml-2">({total} found)</span>}
            </span>
          ) : (
            <span className="text-gray-600">
              Allow location permission or pick a city to discover nearby tools within 20 KM.
            </span>
          )}
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <span className="text-xs font-semibold text-gray-500 uppercase">Radius:</span>
          {RADIUS_OPTIONS.map((r) => (
            <button
              key={r}
              type="button"
              onClick={() => {
                setRadius(r);
                setPage(1);
              }}
              className={classNames(
                'px-3 py-1.5 rounded-lg text-xs font-semibold transition-colors',
                radius === r
                  ? 'bg-primary-600 text-white'
                  : 'bg-gray-100 text-gray-700 hover:bg-gray-200'
              )}
            >
              {r} KM
            </button>
          ))}

          <div className="ml-2 flex rounded-lg border border-gray-200 overflow-hidden">
            <button
              type="button"
              onClick={() => setViewMode('list')}
              className={classNames(
                'px-3 py-1.5 text-xs font-medium inline-flex items-center gap-1',
                viewMode === 'list' ? 'bg-primary-600 text-white' : 'bg-white text-gray-700'
              )}
            >
              <ListIcon size={14} /> List
            </button>
            <button
              type="button"
              onClick={() => setViewMode('map')}
              className={classNames(
                'px-3 py-1.5 text-xs font-medium inline-flex items-center gap-1',
                viewMode === 'map' ? 'bg-primary-600 text-white' : 'bg-white text-gray-700'
              )}
            >
              <MapIcon size={14} /> Map
            </button>
          </div>
        </div>
      </div>

      {/* Manual City / Coordinates Fallback */}
      {(showManual || !coords) && (
        <div className="card p-4 space-y-3 bg-gray-50/70">
          <p className="text-xs font-semibold text-gray-600 uppercase tracking-wider">
            Quick City Selection (or enter manual coordinates)
          </p>
          <div className="flex flex-wrap gap-2">
            {CITY_PRESETS.map((city) => (
              <button
                key={city.label}
                type="button"
                onClick={() => {
                  setCoords({ lat: city.lat, lon: city.lon, label: city.label });
                  setManualLat(String(city.lat));
                  setManualLon(String(city.lon));
                  setError('');
                  setPage(1);
                }}
                className="px-3 py-1.5 rounded-lg text-xs font-medium bg-white border border-gray-200 hover:border-primary-400 hover:text-primary-700 transition-colors"
              >
                {city.label}
              </button>
            ))}
          </div>

          <form onSubmit={handleManualApply} className="flex flex-wrap items-end gap-3 pt-2">
            <div>
              <label className="label text-xs">Latitude</label>
              <input
                type="number"
                step="any"
                value={manualLat}
                onChange={(e) => setManualLat(e.target.value)}
                placeholder="23.0225"
                className="input bg-white w-36 text-sm"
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
                className="input bg-white w-36 text-sm"
              />
            </div>
            <button type="submit" className="btn-primary text-xs px-4 py-2.5">
              Search Coordinates
            </button>
          </form>
        </div>
      )}

      {error && (
        <div className="flex items-center gap-2 rounded-lg bg-amber-50 border border-amber-200 px-4 py-3 text-sm text-amber-800">
          <AlertCircle size={16} className="shrink-0" />
          <span>{error}</span>
        </div>
      )}

      {/* Filters Bar */}
      {coords && (
        <div className="card p-4 grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-6 gap-3 items-end">
          <div className="lg:col-span-2">
            <label className="label text-xs">Search Tool Name</label>
            <div className="relative">
              <Search size={15} className="absolute left-3 top-1/2 -translate-y-1/2 text-gray-400" />
              <input
                type="text"
                value={search}
                onChange={(e) => {
                  setSearch(e.target.value);
                  setPage(1);
                }}
                placeholder="Drill, Ladder, Grinder..."
                className="input pl-9 text-sm"
              />
            </div>
          </div>

          <div>
            <label className="label text-xs">Category</label>
            <select
              value={category}
              onChange={(e) => {
                setCategory(e.target.value);
                setPage(1);
              }}
              className="input text-sm"
            >
              <option value="">All Categories</option>
              {CATEGORIES.map((c) => (
                <option key={c} value={c}>{c}</option>
              ))}
            </select>
          </div>

          <div className="flex gap-2">
            <div className="flex-1">
              <label className="label text-xs">Min ({CURRENCY_SYMBOL})</label>
              <input
                type="number"
                min="0"
                value={minPrice}
                onChange={(e) => {
                  setMinPrice(e.target.value);
                  setPage(1);
                }}
                placeholder="0"
                className="input text-sm"
              />
            </div>
            <div className="flex-1">
              <label className="label text-xs">Max ({CURRENCY_SYMBOL})</label>
              <input
                type="number"
                min="0"
                value={maxPrice}
                onChange={(e) => {
                  setMaxPrice(e.target.value);
                  setPage(1);
                }}
                placeholder="5000"
                className="input text-sm"
              />
            </div>
          </div>

          <div>
            <label className="label text-xs">Sort By</label>
            <select
              value={sort}
              onChange={(e) => {
                setSort(e.target.value as 'nearest' | 'price_asc' | 'price_desc');
                setPage(1);
              }}
              className="input text-sm"
            >
              <option value="nearest">Nearest First</option>
              <option value="price_asc">Price: Low to High</option>
              <option value="price_desc">Price: High to Low</option>
            </select>
          </div>

          <label className="flex items-center gap-2 text-sm text-gray-700 pb-2 cursor-pointer">
            <input
              type="checkbox"
              checked={availableOnly}
              onChange={(e) => {
                setAvailableOnly(e.target.checked);
                setPage(1);
              }}
              className="rounded text-primary-600"
            />
            <SlidersHorizontal size={14} className="text-gray-400" />
            <span>Available only</span>
          </label>
        </div>
      )}

      {/* Results */}
      {coords && loading && (
        <div className="py-16 flex justify-center items-center gap-2 text-gray-500 text-sm">
          <Loader2 size={20} className="animate-spin text-primary-600" />
          <span>Finding tools within {radius} KM...</span>
        </div>
      )}

      {coords && !loading && viewMode === 'map' && (
        <div className="card overflow-hidden">
          <div ref={mapContainerRef} className="w-full h-[460px] z-0" />
        </div>
      )}

      {coords && !loading && viewMode === 'list' && (
        <>
          {tools.length === 0 ? (
            <div className="card p-12 text-center space-y-2">
              <p className="text-lg font-semibold text-gray-800">No tools found within {radius} KM</p>
              <p className="text-sm text-gray-500">Try increasing the radius to 30 KM or 50 KM, or adjusting your filters.</p>
            </div>
          ) : (
            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-6">
              {tools.map((tool) => (
                <div key={tool.id} className="card overflow-hidden flex flex-col hover:shadow-md transition-shadow">
                  <div className="relative h-48 bg-gray-100">
                    <img
                      src={tool.images[0]}
                      alt={tool.name}
                      className="w-full h-full object-cover"
                    />
                    <span className="absolute top-3 left-3 px-2.5 py-1 rounded-full text-xs font-semibold bg-white/95 text-primary-700 shadow-sm">
                      {tool.category}
                    </span>
                    {tool.distanceKm !== undefined && (
                      <span className="absolute top-3 right-3 px-2.5 py-1 rounded-full text-xs font-semibold bg-primary-600 text-white shadow-sm">
                        {tool.distanceKm.toFixed(1)} KM away
                      </span>
                    )}
                  </div>

                  <div className="p-4 flex-1 flex flex-col justify-between space-y-3">
                    <div>
                      <div className="flex items-start justify-between gap-2">
                        <h3 className="font-bold text-gray-900 line-clamp-1">{tool.name}</h3>
                        <span
                          className={classNames(
                            'text-xs font-medium px-2 py-0.5 rounded-full shrink-0',
                            tool.available ? 'bg-green-100 text-green-700' : 'bg-gray-100 text-gray-500'
                          )}
                        >
                          {tool.available ? 'Available' : 'Unavailable'}
                        </span>
                      </div>
                      <p className="text-xs text-gray-500 mt-1">
                        Owner: {tool.ownerName} &bull; {tool.city || tool.location}
                      </p>
                    </div>

                    <div className="flex items-center justify-between pt-2 border-t border-gray-100">
                      <div>
                        <span className="text-lg font-bold text-gray-900">
                          {CURRENCY_SYMBOL}{tool.pricePerDay}
                        </span>
                        <span className="text-xs text-gray-500"> / day</span>
                      </div>
                      <Link
                        to={`/tools/${tool.id}`}
                        className="btn-primary text-xs px-3.5 py-2"
                      >
                        View Details
                      </Link>
                    </div>
                  </div>
                </div>
              ))}
            </div>
          )}

          {totalPages > 1 && (
            <div className="flex justify-center items-center gap-2 pt-4">
              <button
                type="button"
                disabled={page <= 1}
                onClick={() => setPage((p) => Math.max(1, p - 1))}
                className="btn-secondary text-xs px-3 py-1.5 disabled:opacity-50"
              >
                Previous
              </button>
              <span className="text-xs text-gray-600">
                Page {page} of {totalPages}
              </span>
              <button
                type="button"
                disabled={page >= totalPages}
                onClick={() => setPage((p) => Math.min(totalPages, p + 1))}
                className="btn-secondary text-xs px-3 py-1.5 disabled:opacity-50"
              >
                Next
              </button>
            </div>
          )}
        </>
      )}
    </div>
  );
}
