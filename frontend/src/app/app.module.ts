import { NgModule } from '@angular/core';
import { BrowserModule } from '@angular/platform-browser';
import { HttpClientModule } from '@angular/common/http';
import { ReactiveFormsModule } from '@angular/forms';

import { AppComponent } from './app.component';
import { EntryFormComponent } from './components/entry-form/entry-form.component';
import { EntryDashboardComponent } from './components/entry-dashboard/entry-dashboard.component';
import { ProductionAnalyticsComponent } from './components/production-analytics/production-analytics.component';

@NgModule({
  declarations: [
    AppComponent,
    EntryFormComponent,
    EntryDashboardComponent,
    ProductionAnalyticsComponent
  ],
  imports: [
    BrowserModule,
    HttpClientModule,
    ReactiveFormsModule
  ],
  providers: [],
  bootstrap: [AppComponent]
})
export class AppModule { }
