import { TestBed } from '@angular/core/testing';
import { HttpClientTestingModule } from '@angular/common/http/testing';
import { ReactiveFormsModule } from '@angular/forms';
import { AppComponent } from './app.component';
import { EntryDashboardComponent } from './components/entry-dashboard/entry-dashboard.component';
import { EntryFormComponent } from './components/entry-form/entry-form.component';
import { ProductionAnalyticsComponent } from './components/production-analytics/production-analytics.component';

describe('AppComponent', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      declarations: [
        AppComponent,
        EntryDashboardComponent,
        EntryFormComponent,
        ProductionAnalyticsComponent
      ],
      imports: [
        HttpClientTestingModule,
        ReactiveFormsModule
      ]
    }).compileComponents();
  });

  it('should create the app', () => {
    const fixture = TestBed.createComponent(AppComponent);
    const app = fixture.componentInstance;
    expect(app).toBeTruthy();
  });

  it('should render Machine Production Tracker title and sidebar navigation', () => {
    const fixture = TestBed.createComponent(AppComponent);
    fixture.detectChanges();
    const compiled = fixture.nativeElement;
    expect(compiled.textContent).toContain('Machine Production Tracker');
    expect(compiled.textContent).toContain('Operations');
    expect(compiled.textContent).toContain('Overview');
    expect(compiled.textContent).toContain('Production Log');
    expect(compiled.textContent).toContain('Machine Monitoring');
    expect(compiled.textContent).toContain('Insights');
    expect(compiled.textContent).toContain('Analytics');
    expect(compiled.textContent).toContain('Reports');
  });

  it('should collapse and expand sidebar cleanly', () => {
    const fixture = TestBed.createComponent(AppComponent);
    const app = fixture.componentInstance;
    expect(app.sidebarCollapsed).toBeFalse();
    app.toggleSidebarCollapse();
    expect(app.sidebarCollapsed).toBeTrue();
  });
});
