-- Toko: kategori, dan harga yang selalu tampil dengan "Rp".
create function private.price_label(p_text text) returns text
language sql immutable set search_path = '' as $$
    select case
        when t ~ '^\d{1,12}$' then 'Rp ' || replace(to_char(t::bigint, 'FM999,999,999,999'), ',', '.')
        when t ~ '^\d' then 'Rp ' || t
        else regexp_replace(t, '^rp\.?\s*', 'Rp ', 'i') end
    from (select regexp_replace(trim(p_text), '^rp\.?\s*(?=\d+$)', '', 'i') as t) x
$$;
alter table public.affiliate_products add column category text not null default 'Lainnya'
    check (length(category) between 1 and 30);
update public.affiliate_products set price_label = private.price_label(price_label)
where price_label <> private.price_label(price_label);

drop function public.admin_save_product(uuid, text, text, text, text, boolean);
create function public.admin_save_product(p_id uuid, p_title text, p_price text, p_image text, p_url text, p_active boolean, p_category text)
returns void language plpgsql security definer set search_path = '' as $$
declare v_category text := trim(p_category);
begin
    perform private.require_admin();
    if coalesce(trim(p_title), '') = '' or length(trim(p_title)) > 100 or coalesce(trim(p_price), '') = '' or length(trim(p_price)) > 30
       or coalesce(v_category, '') = '' or length(v_category) > 30
       or coalesce(trim(p_image), '') !~ '^https://[^\s]+$' or coalesce(trim(p_url), '') !~ '^https://[^\s]+$' or p_active is null then
        raise exception 'INVALID_INPUT';
    end if;
    -- "jersey" dan "Jersey" tetap satu kategori: ikuti penulisan yang sudah ada.
    select category into v_category from (
        select category from public.affiliate_products where lower(category) = lower(v_category) and id is distinct from p_id
        union all select v_category) c limit 1;
    if p_id is null then
        insert into public.affiliate_products (title, price_label, image_url, affiliate_url, is_active, category)
        values (trim(p_title), private.price_label(p_price), trim(p_image), trim(p_url), p_active, v_category);
    else
        update public.affiliate_products set title = trim(p_title), price_label = private.price_label(p_price), image_url = trim(p_image),
            affiliate_url = trim(p_url), is_active = p_active, category = v_category where id = p_id;
        if not found then raise exception 'PRODUCT_NOT_FOUND'; end if;
    end if;
end $$;

revoke execute on function private.price_label(text) from public, anon, authenticated;
revoke execute on function public.admin_save_product(uuid, text, text, text, text, boolean, text) from public, anon, authenticated;
grant execute on function public.admin_save_product(uuid, text, text, text, text, boolean, text) to authenticated;
