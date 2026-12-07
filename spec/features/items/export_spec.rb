require "features_helper"
require_relative "../shared/common"
require "csv"
require "cgi"
require "zip"
require "rexml/document"

feature "Items Export", type: :feature do
  let(:user) { FactoryBot.create(:user, language_locale: "en-GB") }
  let(:pool) { FactoryBot.create(:inventory_pool) }
  let!(:building) { FactoryBot.create(:building) }
  let!(:room) { FactoryBot.create(:room, building_id: building.id) }

  let(:inventory_code_1) { "EXPORTTEST-#{SecureRandom.hex(4).upcase}" }
  let(:inventory_code_2) { "EXPORTTEST-#{SecureRandom.hex(4).upcase}" }

  let!(:model) { FactoryBot.create(:leihs_model, product: "Export Test Model") }

  let!(:item_1) do
    FactoryBot.create(:item,
      inventory_code: inventory_code_1,
      leihs_model: model,
      inventory_pool: pool,
      owner: pool,
      room: room)
  end

  let!(:item_2) do
    FactoryBot.create(:item,
      inventory_code: inventory_code_2,
      leihs_model: model,
      inventory_pool: pool,
      owner: pool,
      room: room)
  end

  before(:each) do
    FactoryBot.create(:access_right,
      inventory_pool: pool,
      user: user,
      role: :inventory_manager)
  end

  after(:each) do
    cleanup_download("items.csv")
    cleanup_download("items.xlsx")
  end

  # Navigate to search-edit with a pre-encoded filter_q that matches our EXPORTTEST- items.
  # The filter JSON mirrors the shape the page produces when the user types in the
  # inventory_code field: {"$or":[{"$and":[{"inventory_code":{"$ilike":"EXPORTTEST%"}}]}]}
  def search_edit_url(pool_id)
    filter = CGI.escape('{:$or [{:$and [{:inventory_code {:$ilike "EXPORTTEST%"}}]}]}')
    "/inventory/#{pool_id}/search-edit/?filter_q=#{filter}&page=1&size=50"
  end

  # Minimal OOXML reader (rubyzip + rexml). Use local-name() — POI writes a default
  # spreadsheetml namespace, so plain //si / elements["v"] miss nodes.
  def xlsx_local(el, name)
    path = el.is_a?(REXML::Document) ? "//*[local-name()='#{name}']" : ".//*[local-name()='#{name}']"
    REXML::XPath.match(el, path)
  end

  def xlsx_child(el, name)
    el.elements.find { |c| c.name.split(":").last == name }
  end

  def read_xlsx_rows(path)
    Zip::File.open(path) do |zip|
      shared_strings = []
      if (ss = zip.find_entry("xl/sharedStrings.xml"))
        ss_doc = REXML::Document.new(ss.get_input_stream.read)
        shared_strings = xlsx_local(ss_doc, "si").map do |si|
          xlsx_local(si, "t").map { |t| t.text.to_s }.join
        end
      end

      sheet_doc = REXML::Document.new(zip.read("xl/worksheets/sheet1.xml"))
      xlsx_local(sheet_doc, "row").map do |row|
        row.elements.select { |c| c.name.split(":").last == "c" }.map do |cell|
          type = cell.attributes["t"]
          case type
          when "s"
            shared_strings[xlsx_child(cell, "v")&.text.to_i]
          when "inlineStr"
            xlsx_local(cell, "t").map { |t| t.text.to_s }.join
          else
            xlsx_child(cell, "v")&.text
          end
        end
      end
    end
  end

  scenario "export button shows total filtered count when nothing is selected" do
    login(user)
    visit search_edit_url(pool.id)

    expect(page).to have_selector('[data-test-id="export-button"]', wait: 10)

    within('[data-test-id="export-button"]') do
      expect(page).to have_text("2")
    end
  end

  scenario "CSV export of all filtered results downloads a file with the correct rows" do
    login(user)
    visit search_edit_url(pool.id)

    expect(page).to have_selector('[data-test-id="export-button"]', wait: 10)

    find('[data-test-id="export-button"]').click
    click_on "CSV"

    downloaded = wait_for_download("items.csv")
    expect(downloaded).not_to be_nil, "items.csv was not downloaded within the timeout"

    csv = CSV.parse(File.read(downloaded))
    header = csv[0]
    rows = csv[1..]

    expect(header).to include("inventory_code")
    expect(header).to include("product")

    code_idx = header.index("inventory_code")
    exported_codes = rows.map { |row| row[code_idx] }

    expect(exported_codes).to include(inventory_code_1)
    expect(exported_codes).to include(inventory_code_2)
  end

  scenario "export button shows selected count and CSV contains only selected items" do
    login(user)
    visit search_edit_url(pool.id)

    # Wait for the results table to appear
    expect(page).to have_selector("table tbody tr", wait: 10)

    # Select only the first row (index 0 = header checkbox, index 1 = first data row)
    row_checkboxes = all('button[role="checkbox"]')
    row_checkboxes[1].click

    # Badge should now show 1 (selected count)
    within('[data-test-id="export-button"]') do
      expect(page).to have_text("1")
    end

    find('[data-test-id="export-button"]').click
    click_on "CSV"

    downloaded = wait_for_download("items.csv")
    expect(downloaded).not_to be_nil, "items.csv was not downloaded within the timeout"

    csv = CSV.parse(File.read(downloaded))
    header = csv[0]
    rows = csv[1..]

    expect(rows.length).to eq(1)

    code_idx = header.index("inventory_code")
    expect([inventory_code_1, inventory_code_2]).to include(rows.first[code_idx])
  end

  scenario "Excel export downloads a non-empty .xlsx file" do
    login(user)
    visit search_edit_url(pool.id)

    expect(page).to have_selector('[data-test-id="export-button"]', wait: 10)

    find('[data-test-id="export-button"]').click
    click_on "Excel"

    downloaded = wait_for_download("items.xlsx")
    expect(downloaded).not_to be_nil, "items.xlsx was not downloaded within the timeout"
    expect(File.size(downloaded)).to be > 0
  end

  scenario "CSV export on batch-create review page contains only created items" do
    login(user)
    # Other pool item must not appear in the review export
    FactoryBot.create(:item,
      inventory_code: "OTHER-#{SecureRandom.hex(4).upcase}",
      leihs_model: model,
      inventory_pool: pool,
      owner: pool,
      room: room)

    visit "/inventory/#{pool.id}/items/review?ids=#{item_1.id}&ids=#{item_2.id}&mid=#{model.id}"

    expect(page).to have_selector('[data-test-id="export-button"]', wait: 10)
    within('[data-test-id="export-button"]') do
      expect(page).to have_text("2")
    end

    find('[data-test-id="export-button"]').click
    click_on "CSV"

    downloaded = wait_for_download("items.csv")
    expect(downloaded).not_to be_nil, "items.csv was not downloaded within the timeout"

    csv = CSV.parse(File.read(downloaded))
    header = csv[0]
    rows = csv[1..]
    code_idx = header.index("inventory_code")
    exported_codes = rows.map { |row| row[code_idx] }

    expect(rows.length).to eq(2)
    expect(exported_codes).to contain_exactly(inventory_code_1, inventory_code_2)
  end

  scenario "Excel export on batch-create review page contains only created items" do
    login(user)
    other_code = "OTHER-#{SecureRandom.hex(4).upcase}"
    FactoryBot.create(:item,
      inventory_code: other_code,
      leihs_model: model,
      inventory_pool: pool,
      owner: pool,
      room: room)

    visit "/inventory/#{pool.id}/items/review?ids=#{item_1.id}&ids=#{item_2.id}&mid=#{model.id}"

    expect(page).to have_selector('[data-test-id="export-button"]', wait: 10)
    within('[data-test-id="export-button"]') do
      expect(page).to have_text("2")
    end

    find('[data-test-id="export-button"]').click
    click_on "Excel"

    downloaded = wait_for_download("items.xlsx")
    expect(downloaded).not_to be_nil, "items.xlsx was not downloaded within the timeout"
    expect(File.size(downloaded)).to be > 0

    rows = read_xlsx_rows(downloaded)
    header = rows[0]
    data_rows = rows[1..]
    code_idx = header.index("inventory_code")
    expect(code_idx).not_to be_nil, "inventory_code column missing from xlsx header"
    exported_codes = data_rows.map { |row| row[code_idx] }

    expect(data_rows.length).to eq(2)
    expect(exported_codes).to contain_exactly(inventory_code_1, inventory_code_2)
    expect(exported_codes).not_to include(other_code)
  end

  scenario "review page shows not found when no requested items remain" do
    login(user)
    missing_id = SecureRandom.uuid

    visit "/inventory/#{pool.id}/items/review?ids=#{missing_id}&mid=#{model.id}"

    expect(page).to have_content("Page Not Found", wait: 10)
    expect(page).to have_content("The page you're looking for doesn't exist.")
    expect(page).to have_no_selector('[data-test-id="export-button"]')
  end

  scenario "review page shows not found when only some requested items remain" do
    login(user)
    missing_id = SecureRandom.uuid

    visit "/inventory/#{pool.id}/items/review?ids=#{item_1.id}&ids=#{missing_id}&mid=#{model.id}"

    expect(page).to have_content("Page Not Found", wait: 10)
    expect(page).to have_content("The page you're looking for doesn't exist.")
    expect(page).to have_no_selector('[data-test-id="export-button"]')
  end
end
