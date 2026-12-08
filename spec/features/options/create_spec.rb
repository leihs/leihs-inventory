require "features_helper"
require_relative "../shared/common"

feature "Create option", type: :feature do
  let(:user) { FactoryBot.create(:user, language_locale: "en-GB") }
  let(:pool) { FactoryBot.create(:inventory_pool) }

  let(:product) { Faker::Commerce.product_name }
  let(:version) { Faker::Commerce.color }
  let(:inventory_code) { Faker::Code.asin }
  let(:price) { Faker::Commerce.price(range: 1..100.0, as_string: false) }

  before(:each) do
    FactoryBot.create(:access_right,
      inventory_pool: pool,
      user: user,
      role: :inventory_manager)
  end

  scenario "works" do
    login(user)
    visit "/inventory/#{pool.id}/list"
    open_add_inventory_menu
    click_on "New option"

    fill_in "Product", with: product
    fill_in "Version", with: version
    fill_in "Inventory code", with: inventory_code
    fill_in "Price", with: price

    click_on "Save"
    expect_toast("Option successfully created")

    expect(page).to have_content "Inventory List"

    search_in_list("#{product} #{version}")
    expect(page).to have_content "#{product} #{version}"

    find("a", text: "edit").click

    assert_field("Product", product)
    assert_field("Version", version)
    expect(find_field("Inventory code").value).to eq inventory_code
    assert_field("Price", price.to_s)
  end

  scenario "works with images" do
    login(user)
    visit "/inventory/#{pool.id}/list"
    open_add_inventory_menu
    click_on "New option"

    fill_in "Product", with: product
    fill_in "Inventory code", with: inventory_code

    within id: "pool.option.images.title" do
      find("input[type='file']", visible: false).attach_file "./spec/files/anon.jpg"
      find("input[type='file']", visible: false).attach_file "./spec/files/sap.png"
      assert_checked find("tr", text: "anon.jpg").find("button[role='radio']")
      find("tr", text: "sap.png").find("button[role='radio']").click
    end

    click_on "Save"
    expect_toast("Option successfully created")

    option = Option.find(inventory_code: inventory_code)
    cover = Image.find(target_id: option.id, filename: "sap.png", thumbnail: false)
    expect(option.cover_image_id).to eq cover.id

    search_in_list(product)
    expect(page).to have_selector("img[src*='/options/#{option.id}/images/#{cover.id}']")

    find("a", text: "edit").click

    within id: "pool.option.images.title" do
      find("tr", text: "anon.jpg")
      assert_checked find("tr", text: "sap.png").find("button[role='radio']")
    end
  end

  scenario "fails with invalid mandatory fields" do
    login(user)
    visit "/inventory/#{pool.id}/list"
    open_add_inventory_menu
    click_on "New option"

    click_on "Save"
    expect_toast("Option could not be created because 2 fields are invalid")
    expect(page).to have_content "Too small: expected input to have >=1 characters"
    expect(page).to have_content "Too small: expected input to have >=1 characters"
  end

  scenario "fails with confilicting inventory code" do
    FactoryBot.create(:option, inventory_code: inventory_code)
    login(user)
    visit "/inventory/#{pool.id}/list"
    open_add_inventory_menu
    click_on "New option"
    fill_in "Product", with: product
    fill_in "Version", with: version
    fill_in "Inventory code", with: inventory_code
    fill_in "Price", with: price

    click_on "Save"

    expect_toast("A option with this inventory code already exists")
  end

  scenario "cancel works" do
    login(user)
    visit "/inventory/#{pool.id}/list"
    open_add_inventory_menu
    click_on "New option"

    fill_in "Product", with: product
    fill_in "Version", with: version
    fill_in "Inventory code", with: inventory_code
    fill_in "Price", with: price

    choose_from_submit_dropdown("Cancel")

    expect(page).to have_content "Inventory List"
  end
end
