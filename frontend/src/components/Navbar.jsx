import React, { useState, useEffect } from 'react';
import { Menu, X, Download, ExternalLink } from 'lucide-react';
import BrandLogo from './BrandLogo';

/**
 * Navbar component
 * Unified transparent glass navigation bar seamlessly blending with the Hero background:
 * - Transparent / subtle frosted glass at the top, perfectly merging with the twilight sky background
 * - Refined white typography and light brand identity
 * - Translucent glass Google Play & App Store action buttons
 * - Dynamic scroll transition with backdrop blur for subsequent sections
 */
export default function Navbar({ onOpenDemo }) {
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false);
  const [scrolled, setScrolled] = useState(false);

  useEffect(() => {
    const handleScroll = () => {
      setScrolled(window.scrollY > 20);
    };
    window.addEventListener('scroll', handleScroll, { passive: true });
    return () => window.removeEventListener('scroll', handleScroll);
  }, []);

  const navLinks = [
    { label: 'Produk', href: '#fitur' },
    { label: 'Kinematika AI', href: '#kinematika' },
    { label: 'Kamus 3D', href: '#fitur' },
    { label: 'Dokumentasi', href: '#dokumentasi' },
    { label: 'Tentang Kami', href: '#tentang' },
  ];

  return (
    <header
      className={`fixed top-0 inset-x-0 z-50 transition-all duration-300 ${
        scrolled
          ? 'bg-[#181628]/85 backdrop-blur-xl border-b border-white/10 shadow-lg text-white'
          : 'bg-transparent border-b border-white/10 text-white'
      }`}
    >
      <div className="max-w-[1340px] mx-auto h-16 px-4 md:px-8 flex items-center justify-between">
        {/* Brand Logo */}
        <a
          href="#beranda"
          className="flex items-center group select-none hover:opacity-95 transition-opacity"
        >
          <BrandLogo variant="light" size="md" />
        </a>

        {/* Center Nav Links */}
        <nav className="hidden lg:flex items-center gap-8" aria-label="Navigasi Utama">
          {navLinks.map((link) => (
            <a
              key={link.label}
              href={link.href}
              className="text-white/85 text-sm font-w500 hover:text-white transition-colors duration-150 drop-shadow-xs"
            >
              {link.label}
            </a>
          ))}
        </nav>

        {/* Right Actions - Download APK & GitHub Releases */}
        <div className="hidden md:flex items-center gap-2.5">
          <a
            href="https://github.com/Muhfaizr21/BISINDO-Mobile/releases/latest/download/bisindo-ai.apk"
            download="bisindo-ai.apk"
            className="inline-flex items-center gap-2 px-3.5 py-2 rounded-lg border border-white/30 hover:border-white/55 bg-white/15 hover:bg-white/25 text-white text-xs font-w600 transition-all shadow-xs backdrop-blur-md cursor-pointer active:scale-[0.98]"
            title="Download Android APK (bisindo-ai.apk)"
          >
            <Download className="w-4 h-4 shrink-0" />
            <span>Download APK</span>
          </a>

          <a
            href="https://github.com/Muhfaizr21/BISINDO-Mobile/releases/latest"
            target="_blank"
            rel="noopener noreferrer"
            className="inline-flex items-center gap-2 px-3.5 py-2 rounded-lg border border-white/20 hover:border-white/40 bg-black/40 hover:bg-black/60 text-white text-xs font-w540 transition-all shadow-xs backdrop-blur-md cursor-pointer active:scale-[0.98]"
            title="Lihat Daftar Rilis di GitHub"
          >
            <ExternalLink className="w-3.5 h-3.5 shrink-0 text-white" />
            <span>GitHub Releases</span>
          </a>
        </div>

        {/* Mobile Menu Toggle */}
        <div className="lg:hidden flex items-center">
          <button
            type="button"
            onClick={() => setMobileMenuOpen(!mobileMenuOpen)}
            className="p-2 text-white hover:bg-white/15 rounded-lg transition-colors cursor-pointer"
            aria-label="Menu"
          >
            {mobileMenuOpen ? <X className="w-6 h-6" /> : <Menu className="w-6 h-6" />}
          </button>
        </div>
      </div>

      {/* Mobile Menu Dropdown */}
      {mobileMenuOpen && (
        <div className="lg:hidden bg-[#181628]/95 backdrop-blur-2xl border-b border-white/15 px-6 py-6 flex flex-col gap-4 shadow-2xl animate-in fade-in duration-200 text-white">
          <nav className="flex flex-col gap-3">
            {navLinks.map((link) => (
              <a
                key={link.label}
                href={link.href}
                onClick={() => setMobileMenuOpen(false)}
                className="text-white/90 text-base font-w500 py-2 border-b border-white/10 hover:text-white"
              >
                {link.label}
              </a>
            ))}
          </nav>

          <div className="pt-2 flex flex-col gap-2.5">
            <a
              href="https://github.com/Muhfaizr21/BISINDO-Mobile/releases/latest/download/bisindo-ai.apk"
              download="bisindo-ai.apk"
              onClick={() => setMobileMenuOpen(false)}
              className="w-full flex items-center justify-center gap-2.5 py-2.5 px-4 rounded-lg border border-white/30 bg-white/15 text-white font-w600 text-sm shadow-xs hover:bg-white/25"
            >
              <Download className="w-4 h-4 shrink-0" />
              <span>Download APK Android</span>
            </a>
            <a
              href="https://github.com/Muhfaizr21/BISINDO-Mobile/releases/latest"
              target="_blank"
              rel="noopener noreferrer"
              onClick={() => setMobileMenuOpen(false)}
              className="w-full flex items-center justify-center gap-2.5 py-2.5 px-4 rounded-lg bg-black/50 text-white font-w500 text-sm shadow-xs hover:bg-black/70 border border-white/20"
            >
              <ExternalLink className="w-4 h-4 shrink-0" />
              <span>GitHub Releases</span>
            </a>
          </div>
        </div>
      )}
    </header>
  );
}
