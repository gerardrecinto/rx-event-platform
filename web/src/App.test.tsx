import '@testing-library/jest-dom';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { axe, toHaveNoViolations } from 'jest-axe';
import App from './App';
import { demoClient } from './demo';

expect.extend(toHaveNoViolations);

const ready = () => screen.findByRole('table');

test('pages, filters and shows the empty state', async () => {
  const user = userEvent.setup();
  render(<App client={demoClient(0)} />);
  await ready();
  expect(screen.getByText('Page 1 of 4')).toBeInTheDocument();
  await user.click(screen.getByRole('button', { name: 'Next' }));
  expect(await screen.findByText('Page 2 of 4')).toBeInTheDocument();
  await user.selectOptions(screen.getByLabelText('Status'), 'PENDING');
  expect(await screen.findByText('2 matching, newest first')).toBeInTheDocument();
  await user.type(screen.getByLabelText('Search member or NDC'), 'zzz');
  expect(await screen.findByText('No prescriptions match.')).toBeInTheDocument();
});

test('shows an error when the service is down', async () => {
  const client = demoClient(0);
  client.outage = true;
  render(<App client={client} />);
  expect(await screen.findByRole('alert')).toHaveTextContent('Simulated outage');
  expect(screen.queryByRole('table')).not.toBeInTheDocument();
});

test('invalid input is announced, focused and never sent', async () => {
  const user = userEvent.setup();
  const client = demoClient(0);
  const submit = jest.spyOn(client, 'submit');
  render(<App client={client} />);
  const member = screen.getByLabelText('Member id');
  await user.clear(member);
  await user.type(member, '123-45-6789');
  await user.click(screen.getByRole('button', { name: 'Submit' }));
  expect(member).toHaveFocus();
  expect(member).toHaveAttribute('aria-invalid', 'true');
  expect(submit).not.toHaveBeenCalled();
});

test('audit panel takes focus and Escape hands it back', async () => {
  const user = userEvent.setup();
  render(<App client={demoClient(0)} />);
  await ready();
  const view = screen.getAllByRole('button', { name: /Audit trail for/ })[0];
  view.focus();
  await user.keyboard('{Enter}');
  expect(screen.getByRole('heading', { name: /Audit trail for/ })).toHaveFocus();
  await user.keyboard('{Escape}');
  await waitFor(() => expect(view).toHaveFocus());
});

test('has no detectable accessibility violations', async () => {
  const { container } = render(<App client={demoClient(0)} />);
  await ready();
  expect(await axe(container)).toHaveNoViolations();
});
