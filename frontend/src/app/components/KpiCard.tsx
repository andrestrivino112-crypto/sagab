import { AlertTriangle } from "lucide-react";

export function KpiCard({ label, value, sub, icon: Icon, accent = "blue", alert = false, onClick, opensDialog = true, compact = false }: {
  label: string; value: string | number; sub?: string;
  icon: React.ElementType; accent?: "blue"|"green"|"red"|"amber"; alert?: boolean;
  onClick?: () => void; opensDialog?: boolean; compact?: boolean;
}) {
  const styles = {
    blue:  { border:"border-l-[#2E75B6]", bg:"bg-[#EAF2FB]", icon:"text-[#2E75B6]" },
    green: { border:"border-l-[#2E7D32]", bg:"bg-green-50",  icon:"text-[#2E7D32]" },
    red:   { border:"border-l-[#C62828]", bg:"bg-red-50",    icon:"text-[#C62828]" },
    amber: { border:"border-l-amber-500", bg:"bg-amber-50",  icon:"text-amber-600" },
  }[accent];
  const content = (
    <>
      <div className={`${compact ? "h-8 w-8" : "h-10 w-10"} rounded-lg flex items-center justify-center flex-shrink-0 ${styles.bg}`}>
        <Icon size={compact ? 17 : 20} className={styles.icon} aria-hidden="true" />
      </div>
      <div className="flex-1 min-w-0">
        <p className={`${compact ? "mb-0.5 text-[10px]" : "mb-1 text-xs"} font-semibold text-gray-500 uppercase tracking-wider`}>{label}</p>
        <p className={`${compact ? "text-xl" : "text-2xl"} font-bold ${alert ? "text-[#C62828]" : "text-[#1A1A1A]"}`}>{value}</p>
        {sub && <p className="text-xs text-gray-600 mt-0.5">{sub}</p>}
      </div>
      {alert && <AlertTriangle size={15} className="text-[#C62828] flex-shrink-0 mt-1" aria-hidden="true" />}
    </>
  );
  const className = `bg-white rounded-xl border-l-4 ${styles.border} shadow-sm ${compact ? "p-3 gap-3" : "p-5 gap-4"} flex items-start w-full`;

  if (onClick) {
    return (
      <button type="button" onClick={onClick} aria-haspopup={opensDialog ? "dialog" : undefined}
        className={`${className} text-left cursor-pointer transition-shadow hover:shadow-md focus:outline-none focus-visible:ring-2 focus-visible:ring-[#2E75B6]/40`}>
        {content}
      </button>
    );
  }
  return <div className={className}>{content}</div>;
}
