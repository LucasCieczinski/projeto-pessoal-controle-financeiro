import { HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { Observable, switchMap } from 'rxjs';
import { environment } from '../../../environments/environment';
import { AuthService } from '../auth/auth.service';
import { WishlistItem, WishlistItemRequest } from './wishlist.models';

@Injectable({ providedIn: 'root' })
export class WishlistService {
  private readonly http = inject(HttpClient);
  private readonly authService = inject(AuthService);
  private readonly apiUrl = environment.apiUrl;

  listItems(): Observable<WishlistItem[]> {
    return this.http.get<WishlistItem[]>(`${this.apiUrl}/desejos`);
  }

  createItem(request: WishlistItemRequest): Observable<WishlistItem> {
    return this.authService
      .ensureCsrf()
      .pipe(switchMap(() => this.http.post<WishlistItem>(`${this.apiUrl}/desejos`, request)));
  }

  updateItem(id: string, request: WishlistItemRequest): Observable<WishlistItem> {
    return this.authService
      .ensureCsrf()
      .pipe(switchMap(() => this.http.put<WishlistItem>(`${this.apiUrl}/desejos/${id}`, request)));
  }

  markAsPurchased(id: string): Observable<WishlistItem> {
    return this.authService
      .ensureCsrf()
      .pipe(
        switchMap(() => this.http.patch<WishlistItem>(`${this.apiUrl}/desejos/${id}/comprar`, {})),
      );
  }

  deleteItem(id: string): Observable<void> {
    return this.authService
      .ensureCsrf()
      .pipe(switchMap(() => this.http.delete<void>(`${this.apiUrl}/desejos/${id}`)));
  }
}
