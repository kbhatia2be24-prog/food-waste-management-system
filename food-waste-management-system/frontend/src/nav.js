import {
  CalendarCheck, CalendarClock, ClipboardList, UtensilsCrossed, Package, HeartHandshake,
  TrendingUp, FlaskConical, BarChart3, Gauge, ListFilter, AlertTriangle, Cpu, Users,
  Activity, FileClock, FileDown, FileText, CalendarDays, History, Scale, ScanSearch,
  RefreshCcw, UserPlus, Sparkles
} from 'lucide-react'

// `key` is the second half of the "G then <key>" navigation shortcut.
export const MANAGER_SECTIONS = [
  {
    label: 'Operations',
    items: [
      { to: '/manager/today', label: 'Today', end: true, icon: CalendarCheck, key: 't' },
      { to: '/manager/tomorrow', label: 'Tomorrow', icon: CalendarClock, key: 'o' },
      { to: '/manager/daily-entry', label: 'Daily entry', icon: ClipboardList, key: 'e' },
      { to: '/manager/menu', label: 'Menu', icon: UtensilsCrossed, key: 'm' },
      { to: '/manager/inventory', label: 'Inventory', icon: Package, key: 'i' },
      { to: '/manager/donations', label: 'Donations', icon: HeartHandshake, key: 'd' }
    ]
  },
  {
    label: 'Intelligence',
    items: [
      { to: '/manager/forecast', label: 'Forecast', icon: TrendingUp, key: 'f' },
      { to: '/manager/simulator', label: 'What-if simulator', icon: FlaskConical, key: 's' },
      { to: '/manager/insights', label: 'Insights', icon: BarChart3, key: 'n' },
      { to: '/manager/monthly-report', label: 'Monthly report', icon: FileText, key: 'r' }
    ]
  }
]

export const ADMIN_SECTIONS = [
  {
    label: 'Operations',
    items: [
      { to: '/admin/overview', label: 'Overview', end: true, icon: Gauge, key: 'o' },
      { to: '/admin/forecast', label: 'Forecast', icon: TrendingUp, key: 'f' },
      { to: '/admin/donations', label: 'Donations', icon: HeartHandshake, key: 'd' },
      { to: '/admin/reports', label: 'Reports', icon: FileDown, key: 'r' },
      { to: '/admin/monthly-report', label: 'Monthly report', icon: FileText, key: 'm' }
    ]
  },
  {
    label: 'Intelligence',
    items: [
      { to: '/admin/predictions', label: 'Predictions', icon: ListFilter, key: 'p' },
      { to: '/admin/anomalies', label: 'Unusual waste', icon: AlertTriangle, key: 'a' },
      { to: '/admin/ml', label: 'ML model', icon: Cpu, key: 'l' }
    ]
  },
  {
    label: 'Administration',
    items: [
      { to: '/admin/records', label: 'Records', icon: Users, key: 'c' },
      { to: '/admin/system-health', label: 'System health', icon: Activity, key: 'h' },
      { to: '/admin/audit-log', label: 'Audit log', icon: FileClock, key: 'u' }
    ]
  }
]

export const STUDENT_SECTIONS = [
  {
    label: 'My mess',
    items: [
      { to: '/student', label: 'This week', end: true, icon: CalendarDays, key: 'w' },
      { to: '/student/history', label: 'History', icon: History, key: 'h' }
    ]
  }
]

// Task-oriented entries for the command palette. They route to the page where the task lives.
export const QUICK_ACTIONS = {
  MESS_MANAGER: [
    { label: "Log today's quantities & waste", to: '/manager/daily-entry', icon: Scale, keywords: 'entry prepared served leftover plate' },
    { label: 'Request a prediction for tomorrow', to: '/manager/tomorrow', icon: Sparkles, keywords: 'forecast ml attendance' },
    { label: 'Report surplus food for donation', to: '/manager/donations', icon: HeartHandshake, keywords: 'ngo donate surplus' },
    { label: 'Export purchase list', to: '/manager/inventory', icon: Package, keywords: 'csv stock reorder' }
  ],
  ADMIN: [
    { label: 'Scan for unusual waste', to: '/admin/anomalies', icon: ScanSearch, keywords: 'anomaly isolation forest' },
    { label: 'Retrain the ML model', to: '/admin/ml', icon: RefreshCcw, keywords: 'train model metrics' },
    { label: 'Add a student or mess', to: '/admin/records', icon: UserPlus, keywords: 'create user records' },
    { label: 'Download CSV reports', to: '/admin/reports', icon: FileDown, keywords: 'export financial operational' }
  ],
  STUDENT: [
    { label: "Plan this week's meals", to: '/student', icon: CalendarDays, keywords: 'book attend skip rsvp' },
    { label: 'See my booking history', to: '/student/history', icon: History, keywords: 'past streak' }
  ]
}

export function flattenSections(sections) {
  return sections.flatMap((s) => s.items.map((item) => ({ ...item, section: s.label })))
}
