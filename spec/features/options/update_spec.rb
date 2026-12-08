require "features_helper"
require_relative "../shared/common"
require_relative "../shared/price_field_examples"

feature "Update option", type: :feature do
  let(:user) { FactoryBot.create(:user, language_locale: "en-GB") }
  let(:pool) { FactoryBot.create(:inventory_pool) }

  let(:product_old) { Faker::Commerce.product_name }
  let(:product_new) { Faker::Commerce.product_name }

  let(:version_old) { Faker::Commerce.color }
  let(:version_new) { Faker::Commerce.color }

  let(:inventory_code_old) { Faker::Code.asin }
  let(:inventory_code_new) { Faker::Code.asin }

  let(:price_old) { Faker::Commerce.price(range: 1..100.0, as_string: false) }
  let(:price_new) { Faker::Commerce.price(range: 1..100.0, as_string: false) }

  before(:each) do
    FactoryBot.create(:access_right,
      inventory_pool: pool,
      user: user,
      role: :inventory_manager)

    FactoryBot.create(:option,
      inventory_pool: pool,
      product: product_old,
      version: version_old,
      inventory_code: inventory_code_old,
      price: price_old)
  end

  scenario "works" do
    login(user)
    visit "/inventory/#{pool.id}/list"
    dismiss_open_menus
    click_on "Inventory type"
    click_on "Option"
    await_debounce
    search_in_list("#{product_old} #{version_old}")

    within "table" do
      expect(page).to have_selector("tr", text: "#{product_old} #{version_old}", visible: true)
    end

    within find("tr", text: "#{product_old} #{version_old}", visible: true) do
      click_on "edit"
    end

    fill_in "Product", with: product_new
    fill_in "Version", with: version_new
    fill_in "Inventory code", with: inventory_code_new
    fill_in "Price", with: price_new

    dismiss_open_menus
    click_on "Save"
    # Sonner toast starts opacity 0; one-shot body.text raced async submit.
    expect_toast("Option successfully saved")

    expect(page).to have_content "Inventory List"
    search_in_list("#{product_new} #{version_new}")

    within "table" do
      expect(page).to have_selector("tr", text: "#{product_new} #{version_new}", visible: true)
    end

    within find("tr", text: "#{product_new} #{version_new}", visible: true) do
      click_on "edit"
    end

    assert_field("Product", product_new)
    assert_field("Version", version_new)
    assert_field("Inventory code", inventory_code_new)
    assert_field("Price", format_price_display(price_new))
  end

  scenario "updates images" do
    option = Option.find(inventory_code: inventory_code_old)
    image_1 = FactoryBot.create(:image, :for_option,
      target: option,
      real_filename: "anon.jpg")
    FactoryBot.create(:image, :for_option,
      target: option,
      real_filename: "lisp-machine.jpg")
    option.update(cover_image_id: image_1.id)

    login(user)
    visit "/inventory/#{pool.id}/options/#{option.id}"

    within id: "pool.option.images.title" do
      assert_checked find("tr", text: "anon.jpg").find("button[role='radio']")
      find("tr", text: "anon.jpg").all("button").last.click
      find("tr", text: "lisp-machine.jpg").find("button[role='radio']").click
      find("input[type='file']", visible: false).attach_file "./spec/files/sap.png"
    end

    click_on "Save"
    expect_toast("Option successfully saved")
    expect(page).to have_content "Inventory List"

    visit "/inventory/#{pool.id}/options/#{option.id}"

    within id: "pool.option.images.title" do
      expect(page).not_to have_selector("tr", text: "anon.jpg")
      find("tr", text: "sap.png")
      assert_checked find("tr", text: "lisp-machine.jpg").find("button[role='radio']")
    end
  end

  context "price field formatting" do
    before do
      login(user)
      visit "/inventory/#{pool.id}/list"
      dismiss_open_menus
      click_on "Inventory type"
      click_on "Option"
      await_debounce
      search_in_list("#{product_old} #{version_old}")
      within find("tr", text: "#{product_old} #{version_old}", visible: true) do
        click_on "edit"
      end
    end

    include_examples "price field", field_label: "Price"
  end
end
