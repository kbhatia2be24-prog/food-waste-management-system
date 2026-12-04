// Leaf-in-a-plate mark used in the sidebar, login and print header.
export default function BrandMark({ size = 38 }) {
  return (
    <div className="brand-mark" style={{ width: size, height: size }} aria-hidden="true">
      <svg width={size * 0.58} height={size * 0.58} viewBox="0 0 24 24" fill="none">
        <path
          d="M19.5 3.5C12 3.5 5.5 7.6 5.5 14.6c0 1.6.4 3 1.1 4.2 1-4.6 4.1-7.8 8.7-9.8-3.6 2.6-6.1 5.6-7 10.8 1 .5 2.3.7 3.6.7 6.2 0 9.3-5.2 7.6-17z"
          fill="currentColor"
        />
      </svg>
    </div>
  )
}
