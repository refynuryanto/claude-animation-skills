-- Menu Toko di panel admin: mengelola tautan afiliasi (public.affiliate_products).
create function public.admin_products() returns jsonb
language plpgsql stable security definer set search_path = '' as $$
begin
    perform private.require_admin();
    return coalesce((select jsonb_agg(to_jsonb(p) - 'created_at' order by p.created_at desc)
        from public.affiliate_products p), '[]'::jsonb);
end $$;

-- p_id null = produk baru.
create function public.admin_save_product(p_id uuid, p_title text, p_price text, p_image text, p_url text, p_active boolean)
returns void language plpgsql security definer set search_path = '' as $$
begin
    perform private.require_admin();
    if coalesce(trim(p_title), '') = '' or length(trim(p_title)) > 100 or coalesce(trim(p_price), '') = '' or length(trim(p_price)) > 30
       or coalesce(trim(p_image), '') !~ '^https://[^\s]+$' or coalesce(trim(p_url), '') !~ '^https://[^\s]+$' or p_active is null then
        raise exception 'INVALID_INPUT';
    end if;
    if p_id is null then
        insert into public.affiliate_products (title, price_label, image_url, affiliate_url, is_active)
        values (trim(p_title), trim(p_price), trim(p_image), trim(p_url), p_active);
    else
        update public.affiliate_products set title = trim(p_title), price_label = trim(p_price), image_url = trim(p_image),
            affiliate_url = trim(p_url), is_active = p_active where id = p_id;
        if not found then raise exception 'PRODUCT_NOT_FOUND'; end if;
    end if;
end $$;

create function public.admin_delete_product(p_id uuid) returns void
language plpgsql security definer set search_path = '' as $$
begin
    perform private.require_admin();
    delete from public.affiliate_products where id = p_id;
    if not found then raise exception 'PRODUCT_NOT_FOUND'; end if;
end $$;

revoke execute on function public.admin_products(), public.admin_delete_product(uuid),
    public.admin_save_product(uuid, text, text, text, text, boolean) from public, anon, authenticated;
grant execute on function public.admin_products(), public.admin_delete_product(uuid),
    public.admin_save_product(uuid, text, text, text, text, boolean) to authenticated;
