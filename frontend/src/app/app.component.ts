import { Component, ViewChild } from '@angular/core';
import { DashboardSection } from './models/production-entry.model';
import { EntryDashboardComponent } from './components/entry-dashboard/entry-dashboard.component';

interface NavItem {
  id: DashboardSection;
  label: string;
}

interface NavGroup {
  id: string;
  label: string;
  expanded: boolean;
  items: NavItem[];
}

@Component({
  selector: 'app-root',
  templateUrl: './app.component.html',
  styleUrls: ['./app.component.css']
})
export class AppComponent {
  @ViewChild(EntryDashboardComponent) dashboard?: EntryDashboardComponent;

  title = 'Machine Production Tracker';
  activeSection: DashboardSection = 'overview';
  sidebarCollapsed = false;
  mobileNavOpen = false;
  globalSearch = '';
  profileMenuOpen = false;

  readonly navGroups: NavGroup[] = [
    {
      id: 'operations',
      label: 'Operations',
      expanded: true,
      items: [
        { id: 'overview', label: 'Overview' },
        { id: 'production-log', label: 'Production Log' },
        { id: 'machine-monitoring', label: 'Machine Monitoring' }
      ]
    },
    {
      id: 'insights',
      label: 'Insights',
      expanded: true,
      items: [
        { id: 'analytics', label: 'Analytics' },
        { id: 'reports', label: 'Reports' }
      ]
    }
  ];

  get currentFormattedDate(): string {
    return new Intl.DateTimeFormat('en-US', {
      month: 'short',
      day: 'numeric',
      year: 'numeric'
    }).format(new Date());
  }

  get activeEntryCount(): number {
    return this.dashboard ? this.dashboard.filteredEntries.length : 0;
  }

  selectSection(section: DashboardSection): void {
    this.activeSection = section;
    this.mobileNavOpen = false;
  }

  toggleGroup(group: NavGroup): void {
    if (this.sidebarCollapsed) {
      this.sidebarCollapsed = false;
      group.expanded = true;
      return;
    }
    group.expanded = !group.expanded;
  }

  toggleSidebarCollapse(): void {
    this.sidebarCollapsed = !this.sidebarCollapsed;
  }

  toggleMobileNav(): void {
    this.mobileNavOpen = !this.mobileNavOpen;
  }

  closeMobileNav(): void {
    this.mobileNavOpen = false;
  }

  onGlobalSearchChange(value: string): void {
    this.globalSearch = value;
    this.dashboard?.onSearchChange(value);
  }

  toggleProfileMenu(): void {
    this.profileMenuOpen = !this.profileMenuOpen;
  }

  openAddProductionDrawer(): void {
    this.dashboard?.openCreateModal();
  }
}
