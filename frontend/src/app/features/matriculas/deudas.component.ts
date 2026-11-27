import { CurrencyPipe, DecimalPipe } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { MatriculaPorPagar } from '../../core/models/cobro.model';
import { AuthService } from '../../core/services/auth.service';
import { CobroService } from '../../core/services/cobro.service';
import { PageHeaderComponent } from '../../shared/components/page-header/page-header.component';

/**
 * Deudas de matrícula: prematriculados que aún no pagaron. El admin cobra la matrícula desde aquí;
 * al pagarla, la matrícula pasa a «Matrículas por aprobar», donde se aprueba.
 */
@Component({
  selector: 'app-deudas',
  imports: [DecimalPipe, RouterLink, PageHeaderComponent],
  template: `
    <div class="page">
      <app-page-header titulo="Deudas de matrícula" subtitulo="Prematriculados que aún no pagaron su matrícula" />

      <div class="card">
        <div class="card-body">
          <div style="display:flex; align-items:center; gap:12px; flex-wrap:wrap; margin-bottom:12px">
            <span class="badge badge-violet">{{ deudas().length }} pendiente(s)</span>
            <span class="muted">Al pagar la matrícula, pasa a Matrículas por aprobar.</span>
            <span style="flex:1"></span>
            <a class="btn btn-sm" routerLink="/matriculas/aprobaciones">Ver matrículas por aprobar</a>
          </div>

          @if (error()) { <div class="aviso aviso-danger" role="alert">{{ error() }}</div> }
          @if (cargando()) { <p class="muted">Cargando deudas…</p> }

          @if (!cargando() && !error() && deudas().length === 0) {
            <div class="vacio-card">No hay prematriculados con deuda de matrícula.</div>
          }

          @if (deudas().length) {
            <div style="overflow-x:auto">
              <table class="tabla">
                <thead>
                  <tr>
                    <th>Alumno</th>
                    <th>Grado y sección</th>
                    <th class="num">Monto pendiente</th>
                    <th class="num">Crédito a favor</th>
                    <th class="num">Falta cobrar</th>
                    <th></th>
                  </tr>
                </thead>
                <tbody>
                  @for (d of deudas(); track d.matriculaId) {
                    <tr>
                      <td>{{ d.alumnoNombre }}</td>
                      <td>{{ d.detalle?.grado ?? '—' }} {{ d.detalle?.seccion ?? '' }}</td>
                      <td class="num">S/ {{ d.saldo | number: '1.2-2' }}</td>
                      <td class="num">S/ {{ d.credito | number: '1.2-2' }}</td>
                      <td class="num"><strong>S/ {{ d.faltante | number: '1.2-2' }}</strong></td>
                      <td>
                        @if (esAdmin()) {
                          <button type="button" class="btn btn-sm btn-primary" (click)="cobrar(d)" [attr.aria-label]="'Cobrar la matrícula de ' + d.alumnoNombre">Cobrar matrícula</button>
                        } @else {
                          <span class="muted">Lo cobra el administrador</span>
                        }
                      </td>
                    </tr>
                  }
                </tbody>
              </table>
            </div>
          }
        </div>
      </div>
    </div>
  `
})
export class DeudasComponent implements OnInit {
  private readonly api = inject(CobroService);
  private readonly router = inject(Router);
  protected readonly esAdmin = inject(AuthService).isAdmin;

  protected readonly deudas = signal<MatriculaPorPagar[]>([]);
  protected readonly cargando = signal(true);
  protected readonly error = signal<string | null>(null);

  ngOnInit(): void {
    this.api.matriculasPorPagar().subscribe({
      next: l => { this.deudas.set(l); this.cargando.set(false); },
      error: () => { this.error.set('No se pudieron cargar las deudas de matrícula.'); this.cargando.set(false); }
    });
  }

  /** Abre el cobro de la matrícula en «Recibir pago» (solo admin). */
  protected cobrar(d: MatriculaPorPagar): void {
    this.router.navigate(['/pagos/cobrar'], { queryParams: { matriculaId: d.matriculaId } });
  }
}
