/** Colors read CSS variables so light and dark mode switch without per-class overrides. */
const v = (name) => `rgb(var(${name}) / <alpha-value>)`;

/** @type {import('tailwindcss').Config} */
export default {
  darkMode: 'class',
  content: ['./index.html', './src/**/*.{ts,tsx}'],
  theme: {
    extend: {
      colors: {
        canvas: v('--canvas'),
        surface: v('--surface'),
        ink: v('--ink'),
        muted: v('--muted'),
        line: v('--line'),
        navy: { 950: '#070B1F', 900: '#0B1330', 800: '#121C42', 700: '#1B2757' },
        brand: { 400: '#9B84FF', 500: '#7C5CFF', 600: '#6644F0' },
        teal: { 400: '#2DD4BF', 500: '#19C2B0', 600: '#0FA596' },
        danger: '#E5484D',
      },
      fontFamily: {
        sans: ['"Plus Jakarta Sans"', 'Inter', 'ui-sans-serif', 'system-ui', 'sans-serif'],
      },
      borderRadius: { card: '14px' },
    },
  },
  plugins: [],
};
